package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.community.Badge;
import com.localpulse.community.CommunityService;
import com.localpulse.community.CommunityService.Row;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

class CommunityTest extends IntegrationTest {

    @Autowired
    CommunityService community;
    @Autowired
    ReportService reports;
    @Autowired
    MockMvc mvc;

    @Test
    void spottingARealFakeCountsTowardsBadges() {
        UUID spotter = trustedUser();
        var fake = reports.submit(newUser(), new NewReport(ReportType.PLATFORM_ISSUE, "western", "dadar", null, 1, null,
                "fake", at("dadar")));
        reports.vote(spotter, fake.id(), Stance.DENY, at("dadar"));
        reports.vote(trustedUser(), fake.id(), Stance.DENY, at("dadar"));
        assertThat(have(spotter, Badge.FAKE_SPOTTER)).isEqualTo(1);
        assertThat(have(spotter, Badge.LINE_REGULAR)).isEqualTo(1);
        assertThat(earned(spotter, Badge.FIRST_RIGHT)).isTrue();
        assertThat(earned(spotter, Badge.FAKE_SPOTTER)).isFalse();
    }

    @Test
    void aWrongReportBreaksTheRun() {
        UUID user = newUser();
        history(user, "RRRRWRRR");
        assertThat(have(user, Badge.FIVE_IN_A_ROW)).isEqualTo(4);
        history(user, "RR");
        assertThat(earned(user, Badge.FIVE_IN_A_ROW)).isTrue();
        assertThat(have(user, Badge.TEN_RIGHT)).isEqualTo(9);
    }

    @Test
    void resultsOverTheDailyLimitDoNotCount() {
        UUID user = newUser();
        event(user, "CORRECT", 0);
        assertThat(have(user, Badge.FIRST_RIGHT)).isZero();
    }

    @Test
    void onlyPeopleWhoJoinedAreOnTheBoard() {
        UUID hidden = newUser();
        history(hidden, "RRRRR");
        UUID joined = newUser();
        history(joined, "RRR");
        community.setNickname(joined, "Asha");
        assertThat(community.leaderboard(hidden).rows()).extracting(Row::nickname).containsExactly("Asha");
        assertThat(community.leaderboard(null).rows()).noneMatch(Row::mine);

        assertThat(community.setNickname(joined, null).rows()).isEmpty();
    }

    @Test
    void accuracyBeatsVolumeAndOldResultsDropOut() {
        UUID careful = named("Careful");
        history(careful, "RRRR");
        UUID careless = named("Careless");
        history(careless, "RRRRRWW");
        UUID wrong = named("Mostly wrong");
        history(wrong, "RWW");
        assertThat(community.leaderboard(careful).rows()).extracting(Row::nickname).containsExactly("Careful", "Careless");
        clock.advance(Duration.ofDays(31));
        assertThat(community.leaderboard(careful).rows()).isEmpty();
    }

    @Test
    void namesAreUniqueAndCannotLookOfficial() {
        named("Asha");
        assertRefused(() -> named("asha"));
        assertRefused(() -> named("RPF Dadar"));
        assertRefused(() -> named("ab"));
        assertThat(community.setNickname(newUser(), "प्रिया पाटील").nickname()).isEqualTo("प्रिया पाटील");
    }

    @Test
    void badgesArePrivateAndTheBoardIsPublic() throws Exception {
        mvc.perform(get("/api/me/badges")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/leaderboard")).andExpect(status().isOk());
    }

    private UUID named(String nickname) {
        UUID user = newUser();
        community.setNickname(user, nickname);
        return user;
    }

    private void history(UUID user, String results) {
        for (char result : results.toCharArray()) {
            clock.advance(Duration.ofSeconds(1));
            event(user, result == 'R' ? "CORRECT" : "WRONG", result == 'R' ? 1 : 2);
        }
    }

    private void event(UUID user, String outcome, double amount) {
        jdbc.sql("insert into trust_event values (?, ?, ?, ?, ?, ?)").params(UUID.randomUUID(), user, UUID.randomUUID(),
                outcome, amount, Timestamp.from(clock.instant())).update();
    }

    private int have(UUID user, Badge badge) {
        return progress(user, badge).have();
    }

    private boolean earned(UUID user, Badge badge) {
        return progress(user, badge).earned();
    }

    private CommunityService.Progress progress(UUID user, Badge badge) {
        return community.badges(user).stream().filter(item -> item.badge() == badge).findFirst().orElseThrow();
    }

    private static void assertRefused(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ResponseStatusException.class);
    }
}
