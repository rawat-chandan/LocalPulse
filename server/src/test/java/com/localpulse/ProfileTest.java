package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.localpulse.auth.Role;
import com.localpulse.auth.TokenService;
import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.community.ActivityService;
import com.localpulse.community.ActivityService.Activity;
import com.localpulse.community.ActivityService.Place;
import com.localpulse.community.CommunityService;
import com.localpulse.queue.NewQueueReading;
import com.localpulse.queue.QueueService;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportStatus;
import com.localpulse.report.ReportView;
import com.localpulse.trust.TrustService;
import com.localpulse.trust.TrustService.HistoryItem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

class ProfileTest extends IntegrationTest {

    @Autowired
    ReportService reports;
    @Autowired
    CommunityService community;
    @Autowired
    ActivityService activity;
    @Autowired
    QueueService queue;
    @Autowired
    TokenService tokens;
    @Autowired
    TrustService trust;
    @Autowired
    MockMvc mvc;

    @Test
    void historyShowsHowEachResultMovedTheScore() {
        UUID user = newUser();
        settle(report(user, 1), Stance.CONFIRM);
        clock.advance(Duration.ofHours(1));
        settle(report(user, 2), Stance.DENY);

        List<HistoryItem> history = trust.history(user, 20);
        assertThat(history).extracting(HistoryItem::outcome).containsExactly("WRONG", "CORRECT");
        HistoryItem wrong = history.getFirst();
        HistoryItem right = history.getLast();
        assertThat(right.after()).isGreaterThan(right.before());
        assertThat(wrong.after()).isLessThan(wrong.before());
        assertThat(wrong.after()).as("the last step ends at the score shown today")
                .isEqualTo(trust.of(user, Role.COMMUTER).score());
        assertThat(wrong.type()).isEqualTo("PLATFORM_ISSUE");
        assertThat(wrong.stationId()).isEqualTo("dadar");
    }

    @Test
    void ownReportsStayListedAfterTheyEndAndOthersAreNotThere() {
        UUID user = newUser();
        ReportView fake = report(user, 1);
        settle(fake, Stance.DENY);
        clock.advance(Duration.ofMinutes(1));
        ReportView open = report(user, 2);
        report(newUser(), 3);
        assertThat(reports.by(user)).extracting(ReportView::id).containsExactly(open.id(), fake.id());
        assertThat(reports.by(user).getLast().status()).isEqualTo(ReportStatus.REJECTED);

        clock.advance(Duration.ofDays(2));
        assertThat(reports.by(user)).hasSize(2)
                .allSatisfy(report -> assertThat(report.own().canEdit() || report.own().canDelete()).isFalse());
    }

    @Test
    void theCardHasNameLevelAndBadgesAndNothingElse() throws Exception {
        UUID author = trustedUser();
        String id = report(author, 1).id().toString();
        String unnamed = card(id);
        assertThat(unnamed).isEqualTo("{\"name\":null,\"level\":\"TRUSTED\",\"badges\":[]}");

        community.setNickname(author, "Asha");
        settle(reports.by(author).getFirst(), Stance.CONFIRM);
        assertThat(card(id)).isEqualTo("{\"name\":\"Asha\",\"level\":\"TRUSTED\",\"badges\":[\"FIRST_RIGHT\"]}");
    }

    @Test
    void noCardWithoutAnAccountOrForReportsNobodyCanSee() throws Exception {
        ReportView open = report(newUser(), 1);
        mvc.perform(get("/api/reports/" + open.id() + "/reporter")).andExpect(status().isUnauthorized());

        ReportView hidden = reports.submit(newUser(), new NewReport(ReportType.PLATFORM_ISSUE, "western", "dadar", null,
                2, null, null, null));
        assertThat(reports.author(hidden.id())).isEmpty();
        assertThat(reports.author(open.id())).isPresent();
        clock.advance(Duration.ofDays(2));
        assertThat(reports.author(open.id())).as("closed reports name nobody").isEmpty();
    }

    @Test
    void theFeedDoesNotSayWhoReported() throws Exception {
        UUID author = newUser();
        community.setNickname(author, "Asha");
        report(author, 1);
        String feed = mvc.perform(get("/api/reports?line=western&station=dadar")).andReturn().getResponse()
                .getContentAsString();
        assertThat(feed).contains("PLATFORM_ISSUE").doesNotContain("Asha", author.toString(), "commuter-", "\"lat");
    }

    private String card(String reportId) throws Exception {
        return mvc.perform(get("/api/reports/" + reportId + "/reporter")
                        .header("Authorization", "Bearer " + tokens.issue(users.findById(newUser()).orElseThrow())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void activityCountsOwnWorkAndTheStationsUsedMost() {
        UUID user = newUser();
        settle(report(user, 1), Stance.CONFIRM);
        report(user, 2);
        reports.submit(user, new NewReport(ReportType.PLATFORM_ISSUE, "western", "bandra", null, 1, null, null, null));
        reports.vote(user, report(newUser(), 3).id(), Stance.CONFIRM, at("dadar"));
        queue.add(user, "dadar", new NewQueueReading(2, at("dadar")));

        Activity done = activity.of(user);
        assertThat(done.reports()).isEqualTo(3);
        assertThat(done.confirmed()).isEqualTo(1);
        assertThat(done.answers()).isEqualTo(1);
        assertThat(done.queueUpdates()).isEqualTo(1);
        assertThat(done.coachUpdates() + done.lostPosts() + done.sosAnswers()).isZero();
        assertThat(done.places()).containsExactly(new Place("dadar", 2), new Place("bandra", 1));
        assertThat(activity.of(newUser()).places()).isEmpty();
    }

    @Test
    void ownReportsNeedAnAccount() throws Exception {
        mvc.perform(get("/api/me/reports")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/activity")).andExpect(status().isUnauthorized());
    }

    private ReportView report(UUID user, int platform) {
        return reports.submit(user, new NewReport(ReportType.PLATFORM_ISSUE, "western", "dadar", null, platform, null,
                null, at("dadar")));
    }

    private void settle(ReportView report, Stance stance) {
        reports.vote(trustedUser(), report.id(), stance, at("dadar"));
        reports.vote(trustedUser(), report.id(), stance, at("dadar"));
    }
}
