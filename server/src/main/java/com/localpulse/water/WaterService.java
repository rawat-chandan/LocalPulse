package com.localpulse.water;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.localpulse.common.ApiException;
import com.localpulse.network.NetworkService;
import com.localpulse.network.Station;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Monsoon view of a line: where the water is, and where trains may be held because of it. */
@Service
public class WaterService {

    /** @param level 1 beside the tracks, 2 on the tracks, 3 trains cannot pass */
    public record Spot(UUID reportId, String stationId, int level, boolean confirmed, Instant since) {
    }

    /** @param mayStop stations where trains may be held, in line order, the flooded ones included */
    public record LineWater(List<Spot> spots, List<String> mayStop) {
    }

    /** Trains queue behind the water, so a warning covers this many stations on each side. */
    private static final int STATIONS_EACH_SIDE = 2;
    /** Water beside the tracks is worth showing, but does not hold trains. */
    private static final int HOLDS_TRAINS = 2;

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final Clock clock;

    public WaterService(JdbcClient jdbc, NetworkService network, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.clock = clock;
    }

    /**
     * Reports from any line count when their station is on this one: water at Kurla stops both Central and Harbour.
     * Unconfirmed water is listed once a trusted commuter backs it, and never when it came with a burst.
     */
    @Transactional(readOnly = true)
    public LineWater on(String lineId) {
        List<String> stations = network.lines().stream().filter(line -> line.id().equals(lineId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Unknown line: " + lineId))
                .stations().stream().map(Station::id).toList();
        Map<String, Spot> worst = new LinkedHashMap<>();
        jdbc.sql("""
                select r.id as report_id, r.station_id, r.water_level as level, r.status = 'VERIFIED' as confirmed,
                       r.created_at as since
                from report r join line_station s on s.station_id = r.station_id and s.line_id = :line
                where r.type = 'WATERLOGGING' and r.expires_at > :now
                  and (r.status = 'VERIFIED'
                       or (r.status = 'UNVERIFIED' and not r.confirm_burst
                           and exists (select 1 from evidence e where e.report_id = r.id and e.stance = 'CONFIRM'
                                       and e.established and e.location_check = 'NEAR')))
                order by s.seq, confirmed desc, level desc
                """)
                .param("line", lineId).param("now", Timestamp.from(clock.instant()))
                .query(Spot.class).list().forEach(spot -> worst.putIfAbsent(spot.stationId(), spot));

        Set<String> mayStop = new HashSet<>();
        worst.values().stream().filter(spot -> spot.confirmed() && spot.level() >= HOLDS_TRAINS).forEach(spot -> {
            int at = stations.indexOf(spot.stationId());
            mayStop.addAll(stations.subList(Math.max(0, at - STATIONS_EACH_SIDE),
                    Math.min(stations.size(), at + STATIONS_EACH_SIDE + 1)));
        });
        return new LineWater(List.copyOf(worst.values()), stations.stream().filter(mayStop::contains).toList());
    }
}
