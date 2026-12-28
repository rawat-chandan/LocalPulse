package com.localpulse.community;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.localpulse.auth.AccountService;
import com.localpulse.auth.AppUser;
import com.localpulse.common.ApiException;
import com.localpulse.common.RateLimiter;
import com.localpulse.trust.Trust;
import com.localpulse.trust.TrustService;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Badges and the leaderboard. Both are worked out from the trust history and never stored, so they cannot
 * drift from it, and everything that protects trust from farming protects them too.
 */
@Service
public class CommunityService {

    public record Progress(Badge badge, int have, int needed, boolean earned) {
    }

    public record Row(int rank, String nickname, int points, int right, int wrong, boolean mine) {
    }

    /** @param nickname the viewer's own, or null when they are not on the board */
    public record Leaderboard(int days, List<Row> rows, String nickname) {
    }

    public enum Level {
        NEW, TRUSTED, MODERATOR
    }

    /**
     * All that others can learn about the person behind a report. No account id or name either, so two reports of
     * somebody who picked no name cannot be linked by it.
     *
     * @param name   the one they picked themselves, or null
     * @param badges only those they have earned
     */
    public record Card(String name, Level level, List<Badge> badges) {
    }

    private record Counts(int right, int streak, int fakes, int bestLine) {
    }

    private static final Duration WINDOW = Duration.ofDays(30);
    private static final int SHOWN = 20;
    /** Names that would make a commuter look official. */
    private static final Set<String> RESERVED = Set.of("admin", "moderator", "official", "police", "rpf", "grp",
            "railway", "localpulse");

    private final JdbcClient jdbc;
    private final AccountService accounts;
    private final TrustService trust;
    private final RateLimiter limiter;
    private final Clock clock;

    public CommunityService(JdbcClient jdbc, AccountService accounts, TrustService trust, RateLimiter limiter,
            Clock clock) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.trust = trust;
        this.limiter = limiter;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Card card(UUID userId) {
        AppUser user = accounts.get(userId);
        Trust score = trust.of(userId, user.getRole());
        return new Card(user.getNickname(),
                score.moderator() ? Level.MODERATOR : score.established() ? Level.TRUSTED : Level.NEW,
                badges(userId).stream().filter(Progress::earned).map(Progress::badge).toList());
    }

    /** Only credited events count (amount above 0), so the daily limit holds here as well. */
    @Transactional(readOnly = true)
    public List<Progress> badges(UUID userId) {
        Counts counts = jdbc.sql("""
                with history as (
                    select t.id, t.report_id, t.outcome, t.created_at,
                           count(*) filter (where t.outcome = 'WRONG') over (order by t.created_at, t.id) as run
                    from trust_event t where t.user_id = :user and t.amount > 0
                ), credited as (
                    select * from history where outcome = 'CORRECT'
                )
                select (select count(*) from credited) as right,
                       (select coalesce(max(n), 0) from (select count(*) as n from credited group by run) r) as streak,
                       (select count(*) from credited c join report r on r.id = c.report_id
                        where r.status = 'REJECTED') as fakes,
                       (select coalesce(max(n), 0) from (select count(*) as n from credited c
                            join report r on r.id = c.report_id group by r.line_id) l) as best_line
                """).param("user", userId).query(Counts.class).single();
        return Stream.of(Badge.values()).map(badge -> {
            int have = switch (badge) {
                case FIRST_RIGHT, TEN_RIGHT, FIFTY_RIGHT -> counts.right();
                case FIVE_IN_A_ROW -> counts.streak();
                case FAKE_SPOTTER -> counts.fakes();
                case LINE_REGULAR -> counts.bestLine();
            };
            return new Progress(badge, Math.min(have, badge.needed()), badge.needed(), have >= badge.needed());
        }).toList();
    }

    /** Points are what the last 30 days earned minus what they cost. Moderators are left out: they settle reports. */
    @Transactional(readOnly = true)
    public Leaderboard leaderboard(UUID viewer) {
        List<Row> rows = jdbc.sql("""
                select * from (
                    select rank() over (order by points desc, wrong)::int as rank, nickname, points, "right", wrong,
                           coalesce(id = :viewer, false) as mine
                    from (
                        select u.id, u.nickname,
                               sum(case when t.outcome = 'CORRECT' then t.amount else -t.amount end)::int as points,
                               count(*) filter (where t.outcome = 'CORRECT' and t.amount > 0)::int as "right",
                               count(*) filter (where t.outcome = 'WRONG')::int as wrong
                        from app_user u join trust_event t on t.user_id = u.id
                        where u.nickname is not null and u.role <> 'MODERATOR' and t.created_at > :since
                        group by u.id
                    ) totals where points > 0
                ) ranked where rank <= :shown or mine order by rank, nickname
                """)
                .param("viewer", viewer, Types.OTHER)
                .param("since", Timestamp.from(clock.instant().minus(WINDOW))).param("shown", SHOWN)
                .query(Row.class).list();
        return new Leaderboard((int) WINDOW.toDays(), rows, viewer == null ? null : nickname(viewer));
    }

    @Transactional
    public Leaderboard setNickname(UUID userId, String nickname) {
        accounts.get(userId);
        limiter.check("nickname:" + userId, 5, Duration.ofDays(1));
        if (nickname != null) {
            int length = nickname.codePointCount(0, nickname.length());
            if (length < 3 || length > 20) {
                throw ApiException.badRequest("Use 3 to 20 characters.");
            }
            if (Stream.of(nickname.toLowerCase(Locale.ROOT).split(" ")).anyMatch(RESERVED::contains)) {
                throw ApiException.badRequest("That name looks official. Pick another one.");
            }
        }
        try {
            jdbc.sql("update app_user set nickname = :name where id = :user")
                    .param("name", nickname, Types.VARCHAR).param("user", userId).update();
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("Someone already has that name.");
        }
        return leaderboard(userId);
    }

    private String nickname(UUID userId) {
        return jdbc.sql("select coalesce(nickname, '') from app_user where id = ?").param(userId)
                .query(String.class).optional().filter(name -> !name.isEmpty()).orElse(null);
    }
}
