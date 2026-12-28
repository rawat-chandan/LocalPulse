package com.localpulse.trust;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.localpulse.auth.Role;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the trust tables. Other modules read a {@link Trust} and hand back {@link Outcome}s;
 * nothing else can change a score.
 */
@Service
public class TrustService {

    public record Outcome(UUID userId, boolean correct, boolean burst) {
    }

    /**
     * One change of the score.
     *
     * @param before    the score just before, from 0 to 100. Older results fade, so it can be lower than the last `after`
     * @param type      what the report was about, or null when it is gone
     */
    public record HistoryItem(UUID reportId, String outcome, double amount, Instant at, int before, int after,
            String type, String stationId) {
    }

    private record Event(UUID reportId, String outcome, double amount, Instant at, String type, String stationId) {
    }

    private record Profile(double correct, double wrong, Instant updatedAt) {
    }

    private final JdbcClient jdbc;
    private final TrustModel model;
    private final TrustProperties properties;
    private final Clock clock;

    public TrustService(JdbcClient jdbc, TrustModel model, TrustProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.model = model;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Trust of(UUID userId, Role role) {
        if (role == Role.MODERATOR) {
            return new Trust(1, true, true);
        }
        Profile profile = decayed(load(userId), clock.instant());
        double weight = model.weight(profile.correct(), profile.wrong());
        return new Trust(weight, weight >= properties.establishedWeight(), false);
    }

    /** Runs inside the caller's transaction, so a report and its trust changes settle together or not at all. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID reportId, Collection<Outcome> outcomes) {
        // One settlement at a time. Two reports sharing users could otherwise deadlock on their rows.
        jdbc.sql("select 1 from (select pg_advisory_xact_lock(hashtextextended('trust', 0))) locked")
                .query(Integer.class).single();
        outcomes.forEach(outcome -> apply(reportId, outcome));
    }

    private void apply(UUID reportId, Outcome outcome) {
        Instant now = clock.instant();
        jdbc.sql("""
                insert into trust_profile (user_id, correct, wrong, updated_at)
                values (?, 0, 0, ?) on conflict (user_id) do nothing
                """).params(outcome.userId(), Timestamp.from(now)).update();
        Profile profile = decayed(load(outcome.userId()), now);

        double amount = outcome.correct()
                ? (creditedSince(outcome.userId(), now.minus(Duration.ofDays(1))) < properties.dailyCreditLimit() ? 1 : 0)
                : (outcome.burst() ? properties.burstPenalty() : properties.wrongPenalty());

        int added = jdbc.sql("""
                insert into trust_event (id, user_id, report_id, outcome, amount, created_at)
                values (?, ?, ?, ?, ?, ?) on conflict (user_id, report_id) do nothing
                """)
                .params(UUID.randomUUID(), outcome.userId(), reportId, outcome.correct() ? "CORRECT" : "WRONG",
                        amount, Timestamp.from(now))
                .update();
        if (added == 0) {
            return;
        }
        jdbc.sql("update trust_profile set correct = ?, wrong = ?, updated_at = ? where user_id = ?")
                .params(profile.correct() + (outcome.correct() ? amount : 0),
                        profile.wrong() + (outcome.correct() ? 0 : amount),
                        Timestamp.from(now), outcome.userId())
                .update();
    }

    /** The latest changes first. The score is never stored, so each one is worked out again from the start. */
    @Transactional(readOnly = true)
    public List<HistoryItem> history(UUID userId, int limit) {
        List<Event> events = jdbc.sql("""
                select t.report_id, t.outcome, t.amount, t.created_at as at, r.type, r.station_id
                from trust_event t left join report r on r.id = t.report_id
                where t.user_id = ? order by t.created_at, t.id
                """)
                .param(userId)
                .query((rs, row) -> new Event(rs.getObject("report_id", UUID.class), rs.getString("outcome"),
                        rs.getDouble("amount"), rs.getTimestamp("at").toInstant(), rs.getString("type"),
                        rs.getString("station_id")))
                .list();
        List<HistoryItem> items = new ArrayList<>();
        Profile profile = new Profile(0, 0, clock.instant());
        for (Event event : events) {
            Profile then = decayed(profile, event.at());
            boolean correct = event.outcome().equals("CORRECT");
            profile = new Profile(then.correct() + (correct ? event.amount() : 0),
                    then.wrong() + (correct ? 0 : event.amount()), event.at());
            items.add(new HistoryItem(event.reportId(), event.outcome(), event.amount(), event.at(), score(then),
                    score(profile), event.type(), event.stationId()));
        }
        return items.reversed().stream().limit(limit).toList();
    }

    private int score(Profile profile) {
        return new Trust(model.weight(profile.correct(), profile.wrong()), false, false).score();
    }

    private long creditedSince(UUID userId, Instant since) {
        return jdbc.sql("""
                select count(*) from trust_event
                where user_id = ? and outcome = 'CORRECT' and amount > 0 and created_at > ?
                """).params(userId, Timestamp.from(since)).query(Long.class).single();
    }

    private Profile load(UUID userId) {
        return jdbc.sql("select correct, wrong, updated_at from trust_profile where user_id = ?")
                .param(userId)
                .query((rs, row) -> new Profile(rs.getDouble("correct"), rs.getDouble("wrong"),
                        rs.getTimestamp("updated_at").toInstant()))
                .optional()
                .orElseGet(() -> new Profile(0, 0, clock.instant()));
    }

    private Profile decayed(Profile profile, Instant now) {
        Duration age = Duration.between(profile.updatedAt(), now);
        return new Profile(model.decay(profile.correct(), age), model.decay(profile.wrong(), age), now);
    }
}
