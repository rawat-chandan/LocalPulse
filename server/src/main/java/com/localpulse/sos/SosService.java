package com.localpulse.sos;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.localpulse.auth.AccountService;
import com.localpulse.auth.Role;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.integrity.Geo;
import com.localpulse.integrity.Position;
import com.localpulse.live.LiveEvent;
import com.localpulse.network.NetworkService;
import com.localpulse.network.Station;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Passes a call for help to signed-in users around the same station. It contacts no authority.
 *
 * <p>Trust plays no part here on purpose: someone in danger may have signed up a minute ago. Abuse is
 * held back by the location check, one open alert per person and a daily limit instead.
 */
@Service
public class SosService {

    public enum Kind {
        COMING, CALLED
    }

    /** @param mine whether the viewer raised it; nobody else learns who did */
    public record Alert(UUID id, String stationId, String serviceId, String destination, Integer coach, String coachKind,
            Instant createdAt, boolean ended, int coming, int called, boolean mine, boolean iAmComing) {
    }

    /** Wide enough for the longest gap between two stations, the bridge from Mankhurd to Vashi. */
    private static final double NETWORK_RADIUS_M = 6_000;
    private static final double NEARBY_M = 5_000;
    private static final double MAX_ACCURACY_M = 3_000;
    private static final Duration LIFETIME = Duration.ofMinutes(20);

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final AccountService accounts;
    private final RateLimiter limiter;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SosService(JdbcClient jdbc, NetworkService network, AccountService accounts, RateLimiter limiter,
            ApplicationEventPublisher events, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.accounts = accounts;
        this.limiter = limiter;
        this.events = events;
        this.clock = clock;
    }

    /** Raising it again while one is open returns the open one, so a second tap can do no harm. */
    @Transactional
    public Alert raise(UUID userId, NewAlert input) {
        accounts.get(userId);
        Instant now = clock.instant();
        Station station = nearest(input.position());
        if (input.serviceId() != null) {
            NetworkService.Train train = network.train(input.serviceId());
            if (input.coach() != null && input.coach() > train.cars()) {
                throw ApiException.badRequest("This train has " + train.cars() + " coaches.");
            }
        }
        jdbc.sql("update sos_alert set ended_at = expires_at where user_id = ? and ended_at is null and expires_at <= ?")
                .params(userId, Timestamp.from(now)).update();
        int added = jdbc.sql("""
                insert into sos_alert (id, user_id, station_id, service_id, coach, created_at, expires_at)
                values (?, ?, ?, ?, ?, ?, ?) on conflict (user_id) where ended_at is null do nothing
                """)
                .params(UUID.randomUUID(), userId, station.id(), input.serviceId(), input.coach(),
                        Timestamp.from(now), Timestamp.from(now.plus(LIFETIME)))
                .update();
        if (added > 0) {
            limiter.check("sos:" + userId, 3, Duration.ofDays(1));
            announce();
        }
        UUID open = jdbc.sql("select id from sos_alert where user_id = ? and ended_at is null")
                .param(userId).query(UUID.class).single();
        return load(open, userId);
    }

    /** Open alerts around a station, on any line, and always the viewer's own. */
    @Transactional(readOnly = true)
    public List<Alert> nearby(UUID viewer, String stationId) {
        Station here = network.station(stationId);
        List<String> close = network.stations().stream()
                .filter(station -> distance(here, station.lat(), station.lon()) <= NEARBY_M).map(Station::id).toList();
        return jdbc.sql(SELECT + """
                where a.ended_at is null and a.expires_at > :now and (a.station_id in (:close) or a.user_id = :viewer)
                order by a.created_at desc
                """)
                .param("viewer", viewer).param("now", Timestamp.from(clock.instant())).param("close", close)
                .query(SosService::map).list();
    }

    /** "I am coming" has to come from somebody close, or it would give false hope. Calling 139 works from anywhere. */
    @Transactional
    public Alert respond(UUID userId, UUID alertId, Kind kind, Position position) {
        limiter.check("sos-response:" + userId, 20, Duration.ofMinutes(10));
        Alert alert = open(alertId, userId);
        if (alert.mine()) {
            throw ApiException.badRequest("This is your own alert.");
        }
        if (kind == Kind.COMING) {
            if (position == null || position.accuracyM() > MAX_ACCURACY_M
                    || distance(network.station(alert.stationId()), position.lat(), position.lon()) > NEARBY_M) {
                throw ApiException.badRequest("You are not close enough to help in person. You can still call 139.");
            }
        }
        jdbc.sql("""
                insert into sos_response (alert_id, user_id, kind, created_at)
                values (?, ?, ?, ?) on conflict do nothing
                """).params(alertId, userId, kind.name(), Timestamp.from(clock.instant())).update();
        announce();
        return load(alertId, userId);
    }

    /** For the person who raised it, once safe, and for moderators when it is abuse. */
    @Transactional
    public Alert end(UUID userId, UUID alertId) {
        Alert alert = open(alertId, userId);
        if (!alert.mine() && accounts.get(userId).getRole() != Role.MODERATOR) {
            throw ApiException.notFound("Alert not found.");
        }
        jdbc.sql("update sos_alert set ended_at = ? where id = ? and ended_at is null")
                .params(Timestamp.from(clock.instant()), alertId).update();
        announce();
        return load(alertId, userId);
    }

    private Station nearest(Position position) {
        if (position.accuracyM() > MAX_ACCURACY_M) {
            throw ApiException.badRequest("Your location is too vague to alert people nearby. Call 139 now.");
        }
        return network.stations().stream()
                .filter(station -> distance(station, position.lat(), position.lon()) <= NETWORK_RADIUS_M)
                .min(Comparator.comparingDouble(station -> distance(station, position.lat(), position.lon())))
                .orElseThrow(() -> ApiException.badRequest("You are not near the Mumbai local network. Call 112 now."));
    }

    private static double distance(Station station, double lat, double lon) {
        return Geo.distanceM(station.lat(), station.lon(), lat, lon);
    }

    /** Stations are shared between lines, so every line hears about it and each client asks what is near. */
    private void announce() {
        network.lines().forEach(line -> events.publishEvent(new LiveEvent(line.id(), "sos")));
    }

    private Alert open(UUID id, UUID viewer) {
        boolean live = jdbc.sql("select exists (select 1 from sos_alert where id = ? and ended_at is null and expires_at > ?)")
                .params(id, Timestamp.from(clock.instant())).query(Boolean.class).single();
        if (!live) {
            throw ApiException.notFound("This alert is over.");
        }
        return load(id, viewer);
    }

    private Alert load(UUID id, UUID viewer) {
        return jdbc.sql(SELECT + "where a.id = :id").param("viewer", viewer).param("id", id)
                .query(SosService::map).single();
    }

    private static final String SELECT = """
            select a.id, a.station_id, a.service_id, d.name as destination, a.coach, l.kind as coach_kind, a.created_at,
                   a.ended_at is not null as ended, a.user_id = :viewer as mine,
                   (select count(*) from sos_response r where r.alert_id = a.id and r.kind = 'COMING') as coming,
                   (select count(*) from sos_response r where r.alert_id = a.id and r.kind = 'CALLED') as called,
                   exists (select 1 from sos_response r where r.alert_id = a.id and r.kind = 'COMING'
                           and r.user_id = :viewer) as i_am_coming
            from sos_alert a
                     left join service v on v.id = a.service_id
                     left join station d on d.id = v.destination
                     left join coach_layout l on l.cars = coalesce(v.cars, 12) and l.position = a.coach
            """;

    private static Alert map(ResultSet rs, int row) throws SQLException {
        return new Alert(rs.getObject("id", UUID.class), rs.getString("station_id"), rs.getString("service_id"),
                rs.getString("destination"), rs.getObject("coach", Integer.class), rs.getString("coach_kind"),
                rs.getTimestamp("created_at").toInstant(), rs.getBoolean("ended"), rs.getInt("coming"),
                rs.getInt("called"), rs.getBoolean("mine"), rs.getBoolean("i_am_coming"));
    }
}
