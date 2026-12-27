package com.localpulse.integrity;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.localpulse.network.Station;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Decides whether a user is really at the station they are reporting about. */
@Component
public class LocationCheck {

    public enum Result {
        NEAR, NO_LOCATION, LOW_ACCURACY, TOO_FAR, IMPOSSIBLE_TRAVEL;

        public boolean counts() {
            return this == NEAR;
        }
    }

    public record Outcome(Result result, Integer distanceM) {
    }

    private record Sighting(double lat, double lon, Instant at) {
    }

    /** Some of the reported GPS error is forgiven, but never more than this. */
    private static final double ACCURACY_ALLOWANCE_M = 200;

    private final JdbcClient jdbc;
    private final IntegrityProperties properties;
    private final Clock clock;

    public LocationCheck(JdbcClient jdbc, IntegrityProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    public Outcome check(UUID userId, Station station, Position position) {
        return check(userId, station, position, clock.instant());
    }

    /** @param at when the user was there, which is earlier than now for a report written without network */
    public Outcome check(UUID userId, Station station, Position position, Instant at) {
        if (position == null) {
            return new Outcome(Result.NO_LOCATION, null);
        }
        double distance = Geo.distanceM(position.lat(), position.lon(), station.lat(), station.lon());
        int rounded = (int) Math.round(distance);
        if (position.accuracyM() > properties.maxAccuracyM()) {
            return new Outcome(Result.LOW_ACCURACY, rounded);
        }
        double allowed = properties.stationRadiusM() + Math.min(position.accuracyM(), ACCURACY_ALLOWANCE_M);
        if (distance > allowed) {
            return new Outcome(Result.TOO_FAR, rounded);
        }
        return new Outcome(travelledTooFast(userId, station, at) ? Result.IMPOSSIBLE_TRAVEL : Result.NEAR, rounded);
    }

    /** Compares with the last station this user was accepted at. A faked GPS tends to jump across the city. */
    private boolean travelledTooFast(UUID userId, Station station, Instant now) {
        return jdbc.sql("""
                select s.lat, s.lon, seen.at from (
                    (select r.station_id, coalesce(e.seen_at, e.created_at) as at from evidence e join report r on r.id = e.report_id
                     where e.user_id = :user and e.location_check = 'NEAR'
                     order by coalesce(e.seen_at, e.created_at) desc limit 1)
                    union all
                    (select station_id, created_at from crowd_reading
                     where user_id = :user order by created_at desc limit 1)
                    union all
                    (select station_id, created_at from queue_reading
                     where user_id = :user order by created_at desc limit 1)
                ) seen join station s on s.id = seen.station_id
                where seen.at > :since
                """)
                .param("user", userId)
                .param("since", Timestamp.from(now.minus(Duration.ofHours(3))))
                .query((rs, row) -> new Sighting(rs.getDouble("lat"), rs.getDouble("lon"),
                        rs.getTimestamp("at").toInstant()))
                .list().stream()
                .anyMatch(last -> tooFast(last, station, now));
    }

    private boolean tooFast(Sighting last, Station station, Instant now) {
        // The user can be anywhere inside either radius, so only the gap between the circles is certain.
        double certainM = Geo.distanceM(last.lat(), last.lon(), station.lat(), station.lon())
                - 2 * (properties.stationRadiusM() + ACCURACY_ALLOWANCE_M);
        double hours = Math.max(1, Math.abs(Duration.between(last.at(), now).toSeconds())) / 3600.0;
        return certainM > 0 && certainM / 1000 / hours > properties.maxSpeedKmh();
    }
}
