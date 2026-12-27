package com.localpulse.crowd;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.localpulse.auth.AccountService;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.integrity.Position;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;
import com.localpulse.trust.Trust;
import com.localpulse.trust.TrustService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coach-wise crowd meter: one number per coach, from recent readings weighted by trust and freshness. */
@Service
public class CrowdService {

    /** @param level 1 seats free, 2 standing room, 3 packed, 4 cannot board; null without readings */
    public record CoachCrowd(int position, String kind, Double level, int readings, boolean reliable) {
    }

    /** @param emptiest general coach with the lowest reliable level, or null */
    public record TrainCrowd(String serviceId, String destination, List<CoachCrowd> coaches, Integer emptiest) {
    }

    private static final Duration WINDOW = Duration.ofMinutes(45);
    private static final double FRESHNESS_MIN = 15;
    /** New accounts together add at most this much weight to a coach. */
    private static final double NEW_ACCOUNT_CAP = 0.1;

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final AccountService accounts;
    private final TrustService trust;
    private final LocationCheck locationCheck;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CrowdService(JdbcClient jdbc, NetworkService network, AccountService accounts, TrustService trust,
            LocationCheck locationCheck, RateLimiter limiter, ApplicationEventPublisher events, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.accounts = accounts;
        this.trust = trust;
        this.locationCheck = locationCheck;
        this.limiter = limiter;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public TrainCrowd add(UUID userId, NewReading input) {
        limiter.check("crowd:" + userId, 20, Duration.ofMinutes(10));
        NetworkService.Train train = network.train(input.serviceId());
        if (input.coach() > train.cars()) {
            throw ApiException.badRequest("This train has " + train.cars() + " coaches.");
        }
        int due = network.dueMinute(train.id(), input.stationId())
                .orElseThrow(() -> ApiException.badRequest("That train does not stop at this station."));
        int late = LocalTime.now(clock).toSecondOfDay() / 60 - due;
        if (late < -10 || late > 90) {
            throw ApiException.badRequest("That train is not at this station now.");
        }
        LocationCheck.Outcome location = locationCheck.check(userId, network.station(input.stationId()),
                input.position());
        if (!location.result().counts()) {
            throw ApiException.badRequest("You need to be near the station to report the crowd.");
        }
        Trust score = trust.of(userId, accounts.get(userId).getRole());
        jdbc.sql("""
                insert into crowd_reading
                    (id, user_id, service_id, service_date, station_id, coach, level, weight, established, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(UUID.randomUUID(), userId, train.id(), LocalDate.now(clock), input.stationId(), input.coach(),
                        input.level(), score.weight(), score.established(), Timestamp.from(clock.instant()))
                .update();
        events.publishEvent(new TrainSeen(train.id(), input.stationId()));
        events.publishEvent(new LiveEvent(train.lineId(), "crowd"));
        return crowd(train.id());
    }

    private record Reading(int coach, int level, double weight, boolean established) {
    }

    @Transactional(readOnly = true)
    public TrainCrowd crowd(String serviceId) {
        NetworkService.Train train = network.train(serviceId);
        Instant now = clock.instant();
        // Only a user's latest reading for a coach counts, so repeating it adds nothing.
        Map<Integer, List<Reading>> byCoach = jdbc.sql("""
                select distinct on (user_id, coach) coach, level, weight, established, created_at
                from crowd_reading
                where service_id = ? and service_date = ? and created_at > ?
                order by user_id, coach, created_at desc
                """)
                .params(serviceId, LocalDate.now(clock), Timestamp.from(now.minus(WINDOW)))
                .query((rs, row) -> {
                    double age = Duration.between(rs.getTimestamp("created_at").toInstant(), now).toSeconds() / 60.0;
                    return new Reading(rs.getInt("coach"), rs.getInt("level"),
                            rs.getDouble("weight") * Math.exp(-age / FRESHNESS_MIN), rs.getBoolean("established"));
                })
                .list().stream().collect(Collectors.groupingBy(Reading::coach));

        List<CoachCrowd> coaches = network.coaches(train.cars()).stream()
                .map(coach -> summarise(coach, byCoach.getOrDefault(coach.position(), List.of())))
                .toList();
        Integer emptiest = coaches.stream()
                .filter(coach -> coach.kind().equals("GENERAL") && coach.reliable())
                .min(Comparator.comparingDouble(CoachCrowd::level))
                .map(CoachCrowd::position).orElse(null);
        return new TrainCrowd(train.id(), train.destination(), coaches, emptiest);
    }

    private static CoachCrowd summarise(NetworkService.Coach coach, List<Reading> readings) {
        double fresh = readings.stream().filter(r -> !r.established()).mapToDouble(Reading::weight).sum();
        double scale = fresh > NEW_ACCOUNT_CAP ? NEW_ACCOUNT_CAP / fresh : 1;
        double trusted = 0;
        double total = 0;
        double sum = 0;
        for (Reading reading : readings) {
            double weight = reading.weight() * (reading.established() ? 1 : scale);
            total += weight;
            trusted += reading.established() ? weight : 0;
            sum += weight * reading.level();
        }
        Double level = total > 0 ? Math.round(sum / total * 10) / 10.0 : null;
        return new CoachCrowd(coach.position(), coach.kind(), level, readings.size(), trusted > NEW_ACCOUNT_CAP);
    }
}
