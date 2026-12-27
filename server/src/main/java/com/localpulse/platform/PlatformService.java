package com.localpulse.platform;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.localpulse.network.NetworkService;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trains that come on another platform than usual, for people already waiting at the station. */
@Service
public class PlatformService {

    /**
     * @param serviceId   the train, or null when the report is about all trains
     * @param destination where that train goes, or null
     * @param due         its minute at this station, or null
     * @param confirmed   enough trusted people agree. Otherwise one trusted person said so
     */
    public record Change(UUID reportId, String serviceId, String destination, Integer due, int platform,
            boolean confirmed, Instant since) {
    }

    private final JdbcClient jdbc;
    private final NetworkService network;
    private final Clock clock;

    public PlatformService(JdbcClient jdbc, NetworkService network, Clock clock) {
        this.jdbc = jdbc;
        this.network = network;
        this.clock = clock;
    }

    /** One change per train: the confirmed one, or else the newest. */
    @Transactional(readOnly = true)
    public List<Change> changes(String lineId, String stationId) {
        network.requireOnLine(lineId, stationId);
        return jdbc.sql("""
                select * from (
                    select distinct on (w.service_id) w.id as report_id, w.service_id, d.name as destination, t.minute as due,
                           w.platform, w.confirmed, w.created_at as since
                    from warning_report w
                             left join service v on v.id = w.service_id
                             left join station d on d.id = v.destination
                             left join service_stop t on t.service_id = w.service_id and t.station_id = w.station_id
                    where w.type = 'PLATFORM_CHANGE' and w.platform is not null
                      and w.line_id = ? and w.station_id = ? and w.expires_at > ?
                    order by w.service_id, w.confirmed desc, w.created_at desc
                ) newest order by since desc
                """).params(lineId, stationId, Timestamp.from(clock.instant())).query(Change.class).list();
    }
}
