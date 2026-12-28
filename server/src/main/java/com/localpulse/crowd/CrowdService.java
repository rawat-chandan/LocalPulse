package com.localpulse.crowd;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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
import com.localpulse.network.ServiceDay;
import com.localpulse.trust.LevelMeter;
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

    private static final Duration STAYS_IN_COACH = Duration.ofMinutes(10);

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
        if (input.coach() > train.cars() || input.inCoach() > train.cars()) {
            throw ApiException.badRequest("This train has " + train.cars() + " coaches.");
        }
        requireInSight(userId, train, input);
        int due = network.dueMinute(train.id(), input.stationId())
                .orElseThrow(() -> ApiException.badRequest("That train does not stop at this station."));
        ServiceDay today = ServiceDay.now(clock);
        int late = today.minute() - due;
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
                    (id, user_id, service_id, service_date, station_id, coach, in_coach, level, weight, established,
                     created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """)
                .params(UUID.randomUUID(), userId, train.id(), today.date(), input.stationId(), input.coach(),
                        input.inCoach(), input.level(), score.weight(), score.established(), Timestamp.from(clock.instant()))
                .update();
        events.publishEvent(new TrainSeen(train.id(), input.stationId()));
        events.publishEvent(new LiveEvent(train.lineId(), "crowd"));
        return crowd(train.id());
    }

    /** A person sees their own coach and a bit of the next one on each side. For the rest they would be guessing. */
    private void requireInSight(UUID userId, NetworkService.Train train, NewReading input) {
        // Otherwise somebody could say they are in another coach each time, and so report the whole train.
        int inCoach = jdbc.sql("""
                select in_coach from crowd_reading
                where user_id = ? and service_id = ? and created_at > ? and in_coach is not null
                order by created_at desc limit 1
                """)
                .params(userId, train.id(), Timestamp.from(clock.instant().minus(STAYS_IN_COACH)))
                .query(Integer.class).optional().orElse(input.inCoach());
        if (inCoach != input.inCoach()) {
            throw ApiException.badRequest("You said that you are in coach " + inCoach
                    + ". You can pick another one 10 minutes after your last report.");
        }
        if (Math.abs(input.coach() - inCoach) > 1) {
            throw ApiException.badRequest("You can only report your own coach and the one on each side of it.");
        }
    }

    private record Reading(int coach, LevelMeter.Reading said) {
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
                .params(serviceId, ServiceDay.now(clock).date(), Timestamp.from(now.minus(LevelMeter.WINDOW)))
                .query((rs, row) -> new Reading(rs.getInt("coach"), new LevelMeter.Reading(rs.getInt("level"),
                        rs.getDouble("weight"), rs.getBoolean("established"),
                        Duration.between(rs.getTimestamp("created_at").toInstant(), now))))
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
        LevelMeter.Level level = LevelMeter.of(readings.stream().map(Reading::said).toList());
        return new CoachCrowd(coach.position(), coach.kind(), level.value(), level.readings(), level.reliable());
    }
}
