package com.localpulse.integrity;

import java.sql.Timestamp;
import java.time.Clock;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Spots many accounts saying the same thing at once. It counts per station and report type, not per
 * report, so spreading the claim over several trains or platforms does not hide it. A real incident
 * also draws a crowd, which is why most of the accounts must be new before it counts as a burst.
 */
@Component
public class BurstDetector {

    private final JdbcClient jdbc;
    private final IntegrityProperties properties;
    private final Clock clock;

    public BurstDetector(JdbcClient jdbc, IntegrityProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    public boolean detect(String stationId, ReportType type, Stance stance) {
        record Counts(long accounts, long fresh) {
        }
        Counts counts = jdbc.sql("""
                select count(distinct e.user_id) as accounts,
                       count(distinct e.user_id) filter (where not e.established) as fresh
                from evidence e join report r on r.id = e.report_id
                where r.station_id = ? and r.type = ? and e.stance = ? and e.created_at > ?
                """)
                .params(stationId, type.name(), stance.name(),
                        Timestamp.from(clock.instant().minus(properties.burstWindow())))
                .query(Counts.class).single();
        return counts.accounts() >= properties.burstAccounts()
                && counts.fresh() >= properties.burstNewShare() * counts.accounts();
    }
}
