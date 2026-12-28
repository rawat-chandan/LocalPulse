package com.localpulse.community;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.localpulse.auth.AccountService;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What somebody has done so far. Only for that person: the places they report from say where they travel. */
@Service
public class ActivityService {

    /** @param reports how many of their reports were about this station */
    public record Place(String stationId, int reports) {
    }

    /**
     * @param confirmed how many of their reports others confirmed
     * @param answers   how often they said yes or no to somebody else's report
     * @param lostPosts lost and found together
     * @param sosAnswers alerts of others they reacted to
     * @param places    where most of their reports are from, the first one most often
     */
    public record Activity(Instant since, int reports, int confirmed, int answers, int coachUpdates, int queueUpdates,
            int lostPosts, int sosAnswers, List<Place> places) {
    }

    private record Counts(int reports, int confirmed, int answers, int coachUpdates, int queueUpdates, int lostPosts,
            int sosAnswers) {
    }

    private static final int PLACES = 3;

    private final JdbcClient jdbc;
    private final AccountService accounts;

    ActivityService(JdbcClient jdbc, AccountService accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Activity of(UUID userId) {
        Instant since = accounts.get(userId).getCreatedAt();
        // A confirmed report that is over by now was confirmed all the same.
        Counts counts = jdbc.sql("""
                select (select count(*) from report where author_id = :user) as reports,
                       (select count(*) from report where author_id = :user and status in ('VERIFIED', 'CLEARED')
                           and settled_at is not null) as confirmed,
                       (select count(*) from evidence e join report r on r.id = e.report_id
                           where e.user_id = :user and r.author_id is distinct from :user) as answers,
                       (select count(*) from crowd_reading where user_id = :user) as coach_updates,
                       (select count(*) from queue_reading where user_id = :user) as queue_updates,
                       (select count(*) from lost_item where user_id = :user) as lost_posts,
                       (select count(distinct alert_id) from sos_response where user_id = :user) as sos_answers
                """).param("user", userId).query(Counts.class).single();
        List<Place> places = jdbc.sql("""
                select station_id, count(*)::int as reports from report where author_id = :user
                group by station_id order by count(*) desc, max(created_at) desc limit :shown
                """).param("user", userId).param("shown", PLACES).query(Place.class).list();
        return new Activity(since, counts.reports(), counts.confirmed(), counts.answers(), counts.coachUpdates(),
                counts.queueUpdates(), counts.lostPosts(), counts.sosAnswers(), places);
    }
}
