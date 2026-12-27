package com.localpulse.queue;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.localpulse.auth.AccountService;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;
import com.localpulse.trust.LevelMeter;
import com.localpulse.trust.Trust;
import com.localpulse.trust.TrustService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Ticket queue meter: how long the line at the ticket window is, told by people standing in it. */
@Service
public class QueueService {

    /**
     * @param level     1 under 5 minutes, 2 up to 10, 3 up to 20, 4 more; null without readings
     * @param reliable  a trusted person said so
     * @param updatedAt the latest reading, or null
     */
    public record Queue(Double level, int readings, boolean reliable, Instant updatedAt) {
    }

    private record Row(int level, double weight, boolean established, Instant createdAt) {
    }

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final AccountService accounts;
    private final TrustService trust;
    private final LocationCheck locationCheck;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public QueueService(JdbcClient jdbc, NetworkService network, AccountService accounts, TrustService trust,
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
    public Queue add(UUID userId, String stationId, NewQueueReading input) {
        limiter.check("queue:" + userId, 10, Duration.ofMinutes(10));
        LocationCheck.Outcome location = locationCheck.check(userId, network.station(stationId), input.position());
        if (!location.result().counts()) {
            throw ApiException.badRequest("You need to be near the station to report the ticket queue.");
        }
        Trust score = trust.of(userId, accounts.get(userId).getRole());
        jdbc.sql("insert into queue_reading (id, user_id, station_id, level, weight, established, created_at) values (?, ?, ?, ?, ?, ?, ?)")
                .params(UUID.randomUUID(), userId, stationId, input.level(), score.weight(), score.established(),
                        Timestamp.from(clock.instant()))
                .update();
        // A station can be on several lines, and all of them share the ticket windows.
        network.lines().stream()
                .filter(line -> line.stations().stream().anyMatch(station -> station.id().equals(stationId)))
                .forEach(line -> events.publishEvent(new LiveEvent(line.id(), "queue")));
        return at(stationId);
    }

    @Transactional(readOnly = true)
    public Queue at(String stationId) {
        network.station(stationId);
        Instant now = clock.instant();
        // Only a user's latest reading counts, so repeating it adds nothing.
        List<Row> rows = jdbc.sql("""
                select distinct on (user_id) level, weight, established, created_at
                from queue_reading where station_id = ? and created_at > ?
                order by user_id, created_at desc
                """).params(stationId, Timestamp.from(now.minus(LevelMeter.WINDOW))).query(Row.class).list();
        LevelMeter.Level level = LevelMeter.of(rows.stream()
                .map(row -> new LevelMeter.Reading(row.level(), row.weight(), row.established(),
                        Duration.between(row.createdAt(), now)))
                .toList());
        return new Queue(level.value(), level.readings(), level.reliable(),
                rows.stream().map(Row::createdAt).max(Instant::compareTo).orElse(null));
    }
}
