package com.localpulse.crowd;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import com.localpulse.common.Stance;
import com.localpulse.integrity.ConsensusEngine.Vote;
import com.localpulse.network.ServiceDay;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Crowd readings double as proof that a train came: you cannot be in coach 4 of a train that never arrived. */
@Service
public class SightingService {

    private final JdbcClient jdbc;
    private final Clock clock;

    public SightingService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** One denial per user who was seen on the train at this station today and has not voted themselves. */
    public List<Vote> denials(UUID reportId, String serviceId, String stationId) {
        return jdbc.sql("""
                select distinct on (c.user_id) c.weight, c.established, u.role = 'MODERATOR' as moderator
                from crowd_reading c join app_user u on u.id = c.user_id
                where c.service_id = ? and c.station_id = ? and c.service_date = ?
                  and not exists (select 1 from evidence e where e.report_id = ? and e.user_id = c.user_id)
                order by c.user_id, c.created_at desc
                """)
                .params(serviceId, stationId, ServiceDay.now(clock).date(), reportId)
                .query((rs, row) -> new Vote(Stance.DENY, rs.getDouble("weight"), rs.getBoolean("established"),
                        rs.getBoolean("moderator")))
                .list();
    }
}
