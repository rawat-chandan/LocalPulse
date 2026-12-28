package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import com.localpulse.auth.Role;
import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.integrity.Position;
import com.localpulse.integrity.ScheduleCheck;
import com.localpulse.report.Explanation;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportEdit;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportStatus;
import com.localpulse.report.ReportView;
import com.localpulse.trust.TrustService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class ReportFlowTest extends IntegrationTest {

    @Autowired
    ReportService reports;
    @Autowired
    CrowdService crowd;
    @Autowired
    TrustService trust;

    @Test
    void batchOfNewAccountsCannotSwingAReport() {
        String train = trainDue(-15);
        ReportView last = null;
        for (int i = 0; i < 60; i++) {
            last = neverCame(newUser(), train, at("dadar"));
        }
        assertThat(last.confirmations()).isEqualTo(60);
        assertThat(last.status()).isEqualTo(ReportStatus.UNVERIFIED);
        assertThat(last.suspicious()).isTrue();
        assertThat(last.credibility()).isZero();

        reports.vote(trustedUser(), last.id(), Stance.DENY, at("dadar"));
        ReportView settled = reports.vote(trustedUser(), last.id(), Stance.DENY, at("dadar"));
        assertThat(settled.status()).isEqualTo(ReportStatus.REJECTED);
        assertThat(feed()).isEmpty();
    }

    @Test
    void burstIsFoundEvenWhenSpreadOverSeveralPlatforms() {
        for (int i = 0; i < 9; i++) {
            platformIssue(newUser(), 1 + i % 3, at("dadar"));
        }
        assertThat(feed()).hasSize(3).allMatch(ReportView::suspicious);
    }

    @Test
    void explanationShowsWhyABurstCountsForNothing() {
        ReportView last = null;
        for (int i = 0; i < 10; i++) {
            last = platformIssue(newUser(), 1, at("dadar"));
        }
        reports.vote(newUser(), last.id(), Stance.CONFIRM, null);
        reports.vote(trustedUser(), last.id(), Stance.DENY, at("dadar"));

        Explanation why = reports.explain(last.id());
        assertThat(why.confirm().fresh()).isEqualTo(10);
        assertThat(why.confirm().burst()).isTrue();
        assertThat(why.confirm().freshWeight()).isZero();
        assertThat(why.confirm().ignored()).isEqualTo(1);
        assertThat(why.deny().trusted()).isEqualTo(1);
        assertThat(why.deny().trustedWeight()).isEqualTo(why.oppose()).isGreaterThan(0.7);
        assertThat(why.leadNeeded()).isEqualTo(1.0);
    }

    @Test
    void explanationCountsPeopleOnBoardAndLeavesOutLateAnswers() {
        String train = trainDue(-5);
        ReportView claim = neverCame(newUser(), train, at("dadar"));
        crowd.add(trustedUser(), new NewReading(train, "dadar", 5, 3, at("dadar")));
        Explanation why = reports.explain(claim.id());
        assertThat(why.onBoard()).isEqualTo(1);
        assertThat(why.deny().trusted()).isEqualTo(1);

        ReportView water = platformIssue(trustedUser(), 6, at("dadar"));
        reports.vote(trustedUser(), water.id(), Stance.CONFIRM, at("dadar"));
        reports.vote(trustedUser(), water.id(), Stance.DENY, at("dadar"));
        assertThat(reports.explain(water.id()).status()).isEqualTo(ReportStatus.VERIFIED);
        assertThat(reports.explain(water.id()).deny().trusted()).isZero();
    }

    @Test
    void trustedCrowdIsNotABurst() {
        for (int i = 0; i < 12; i++) {
            platformIssue(trustedUser(), 6, at("dadar"));
        }
        assertThat(feed()).singleElement().satisfies(report -> {
            assertThat(report.suspicious()).isFalse();
            assertThat(report.status()).isEqualTo(ReportStatus.VERIFIED);
        });
    }

    @Test
    void slowTrickleOfNewAccountsIsStillCapped() {
        for (int i = 0; i < 30; i++) {
            platformIssue(newUser(), 6, at("dadar"));
            clock.advance(Duration.ofMinutes(2));
        }
        assertThat(feed()).singleElement().satisfies(report -> {
            assertThat(report.suspicious()).isFalse();
            assertThat(report.status()).isEqualTo(ReportStatus.UNVERIFIED);
        });
    }

    @Test
    void onlyUsersNearTheStationCount() {
        UUID far = trustedUser();
        ReportView report = platformIssue(far, 6, at("borivali"));
        assertThat(report.mine().counted()).isFalse();
        assertThat(report.mine().locationCheck()).isEqualTo(LocationCheck.Result.TOO_FAR);
        assertThat(report.confirmations()).isZero();
        assertThat(feed()).isEmpty();
        assertThat(reports.feed("western", null, far)).hasSize(1);

        assertThat(platformIssue(trustedUser(), 6, null).mine().locationCheck())
                .isEqualTo(LocationCheck.Result.NO_LOCATION);
        Position vague = new Position(at("dadar").lat(), at("dadar").lon(), 5000);
        assertThat(platformIssue(trustedUser(), 6, vague).mine().locationCheck())
                .isEqualTo(LocationCheck.Result.LOW_ACCURACY);
    }

    @Test
    void answerFromTheStationIsNotReplacedFromAfar() {
        ReportView report = platformIssue(newUser(), 6, at("dadar"));
        UUID user = newUser();
        reports.vote(user, report.id(), Stance.CONFIRM, at("dadar"));
        assertThatThrownBy(() -> reports.vote(user, report.id(), Stance.DENY, null))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(feed()).singleElement().satisfies(view -> assertThat(view.confirmations()).isEqualTo(2));
    }

    @Test
    void authorsEditOrDeleteInsteadOfVoting() {
        UUID author = trustedUser();
        ReportView report = platformIssue(author, 6, at("dadar"));
        assertThat(report.own()).isEqualTo(new ReportView.Own(true, true));
        assertThatThrownBy(() -> reports.vote(author, report.id(), Stance.DENY, at("dadar")))
                .hasMessageContaining("your own report");
        assertThatThrownBy(() -> reports.edit(trustedUser(), report.id(), new ReportEdit(null, 2, null, null, null)))
                .hasMessageContaining("no such report");
        assertThatThrownBy(() -> reports.delete(trustedUser(), report.id())).hasMessageContaining("no such report");

        ReportView edited = reports.edit(author, report.id(), new ReportEdit(null, 2, null, "Near the stairs", null));
        assertThat(edited.platform()).isEqualTo(2);
        assertThat(edited.confirmations()).isEqualTo(1);
        assertThat(platformIssue(newUser(), 6, at("dadar")).id()).as("the old claim is free again").isNotEqualTo(report.id());
        assertThatThrownBy(() -> reports.edit(author, report.id(), new ReportEdit(null, 6, null, null, null)))
                .hasMessageContaining("already");

        reports.delete(author, report.id());
        assertThat(feed()).noneMatch(view -> view.id().equals(report.id()));
    }

    @Test
    void anAnsweredReportCannotBeChangedIntoAnother() {
        UUID author = newUser();
        ReportView report = platformIssue(author, 6, at("dadar"));
        reports.vote(newUser(), report.id(), Stance.CONFIRM, at("dadar"));
        assertThat(reports.feed("western", "dadar", author).getFirst().own()).isEqualTo(new ReportView.Own(false, true));
        assertThatThrownBy(() -> reports.edit(author, report.id(), new ReportEdit(null, 2, null, null, null)))
                .hasMessageContaining("Others have answered");
        reports.delete(author, report.id());
        assertThat(feed()).singleElement().satisfies(view -> assertThat(view.confirmations()).isEqualTo(1));
    }

    @Test
    void editingStopsAfterAWhileAndDeletingWhenConfirmed() {
        UUID author = trustedUser();
        ReportView report = platformIssue(author, 6, at("dadar"));
        clock.advance(Duration.ofMinutes(16));
        assertThatThrownBy(() -> reports.edit(author, report.id(), new ReportEdit(null, 2, null, null, null)))
                .hasMessageContaining("too late");
        assertThat(reports.vote(trustedUser(), report.id(), Stance.CONFIRM, at("dadar")).status())
                .isEqualTo(ReportStatus.VERIFIED);
        assertThatThrownBy(() -> reports.delete(author, report.id())).hasMessageContaining("stays");
    }

    @Test
    void takingBackADeniedReportClosesItWithoutAPenalty() {
        UUID author = newUser();
        ReportView report = platformIssue(author, 6, at("dadar"));
        reports.vote(trustedUser(), report.id(), Stance.DENY, at("dadar"));
        reports.delete(author, report.id());
        assertThat(feed()).isEmpty();
        assertThat(trust.history(author, 5)).isEmpty();
    }

    @Test
    void jumpingAcrossTheCityIsNotBelieved() {
        UUID user = trustedUser();
        assertThat(platformIssue(user, 6, at("dadar")).mine().counted()).isTrue();
        clock.advance(Duration.ofMinutes(2));
        NewReport away = new NewReport(ReportType.PLATFORM_ISSUE, "western", "virar", null, 2, null, null, at("virar"));
        assertThat(reports.submit(user, away).mine().locationCheck())
                .isEqualTo(LocationCheck.Result.IMPOSSIBLE_TRAVEL);
        clock.advance(Duration.ofMinutes(90));
        assertThat(reports.submit(user, away).mine().counted()).isTrue();
    }

    @Test
    void onlyTheOwnCoachAndItsNeighboursCanBeReported() {
        String train = trainDue(0);
        UUID user = trustedUser();
        for (int coach = 4; coach <= 6; coach++) {
            crowd.add(user, new NewReading(train, "dadar", coach, 2, at("dadar"), 5));
        }
        assertThatThrownBy(() -> crowd.add(user, new NewReading(train, "dadar", 7, 2, at("dadar"), 5)))
                .hasMessageContaining("your own coach");
        assertThatThrownBy(() -> crowd.add(user, new NewReading(train, "dadar", 9, 2, at("dadar"), 9)))
                .hasMessageContaining("in coach 5");
        clock.advance(Duration.ofMinutes(11));
        crowd.add(user, new NewReading(train, "dadar", 9, 2, at("dadar"), 9));
        assertThatThrownBy(() -> crowd.add(trustedUser(), new NewReading(train, "dadar", 12, 2, at("dadar"), 13)))
                .hasMessageContaining("12 coaches");
    }

    @Test
    void trainThatIsNotDueYetCannotBeMissing() {
        ReportView early = neverCame(trustedUser(), trainDue(5), at("dadar"));
        assertThat(early.scheduleCheck()).isEqualTo(ScheduleCheck.Result.CONTRADICTED);
        ReportView real = neverCame(trustedUser(), trainDue(-15), at("dadar"));
        assertThat(real.scheduleCheck()).isEqualTo(ScheduleCheck.Result.CONSISTENT);
        assertThat(real.credibility()).isGreaterThan(early.credibility());
    }

    @Test
    void peopleOnBoardDisproveATrainThatNeverCame() {
        String train = trainDue(-15);
        UUID liar = newUser();
        neverCame(liar, train, at("dadar"));
        for (int i = 0; i < 2; i++) {
            crowd.add(trustedUser(), new NewReading(train, "dadar", 4, 3, at("dadar")));
        }
        assertThat(feed()).isEmpty();
        assertThat(trust.of(liar, Role.COMMUTER).weight()).isZero();
    }

    @Test
    void verifiedReportEarnsTrustAndWrongVoteCostsIt() {
        UUID honest = newUser();
        UUID liar = newUser();
        ReportView report = platformIssue(honest, 6, at("dadar"));
        reports.vote(liar, report.id(), Stance.DENY, at("dadar"));
        reports.vote(trustedUser(), report.id(), Stance.CONFIRM, at("dadar"));
        assertThat(reports.vote(trustedUser(), report.id(), Stance.CONFIRM, at("dadar")).status())
                .isEqualTo(ReportStatus.VERIFIED);

        assertThat(trust.of(honest, Role.COMMUTER).weight()).isGreaterThan(0.02);
        assertThat(trust.of(liar, Role.COMMUTER).weight()).isZero();
        assertThat(trust.history(honest, 5)).hasSize(1);

        UUID late = newUser();
        reports.vote(late, report.id(), Stance.CONFIRM, at("dadar"));
        assertThat(trust.history(late, 5)).as("agreeing after the fact earns nothing").isEmpty();
    }

    @Test
    void trustCannotBeFarmedInADay() {
        UUID user = newUser();
        for (int platform = 1; platform <= 8; platform++) {
            ReportView report = platformIssue(user, platform, at("dadar"));
            reports.vote(moderator(), report.id(), Stance.CONFIRM, at("dadar"));
        }
        assertThat(trust.history(user, 20)).hasSize(8);
        assertThat(trust.history(user, 20).stream().mapToDouble(TrustService.HistoryItem::amount).sum()).isEqualTo(3);
    }

    @Test
    void trustedUsersCanCloseAReportThatIsOver() {
        ReportView report = platformIssue(moderator(), 6, at("dadar"));
        assertThat(report.status()).isEqualTo(ReportStatus.VERIFIED);
        reports.vote(trustedUser(), report.id(), Stance.DENY, at("dadar"));
        assertThat(reports.vote(trustedUser(), report.id(), Stance.DENY, at("dadar")).status())
                .isEqualTo(ReportStatus.CLEARED);
    }

    @Test
    void parallelVotesSettleExactlyOnce() throws Exception {
        ReportView report = platformIssue(newUser(), 6, at("dadar"));
        List<Callable<ReportView>> votes = IntStream.range(0, 20)
                .mapToObj(i -> trustedUser())
                .map(user -> (Callable<ReportView>) () ->
                        reports.vote(user, report.id(), Stance.CONFIRM, at("dadar")))
                .toList();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var vote : pool.invokeAll(votes)) {
                vote.get();
            }
        }
        assertThat(feed()).singleElement().satisfies(view -> {
            assertThat(view.confirmations()).isEqualTo(21);
            assertThat(view.status()).isEqualTo(ReportStatus.VERIFIED);
        });
        assertThat(jdbc.sql("select count(*) from trust_event").query(Long.class).single())
                .as("the author and the two votes that settled it").isEqualTo(3);
    }

    @Test
    void trustDecidesTheOrderOfTheFeed() {
        platformIssue(newUser(), 1, at("dadar"));
        platformIssue(trustedUser(), 2, at("dadar"));
        platformIssue(moderator(), 3, at("dadar"));
        assertThat(feed()).extracting(ReportView::platform).containsExactly(3, 2, 1);
    }

    @Test
    void crowdMeterFollowsTrustedReadings() {
        String train = trainDue(-2);
        for (int i = 0; i < 15; i++) {
            crowd.add(newUser(), new NewReading(train, "dadar", 5, 1, at("dadar")));
        }
        assertThat(crowd.crowd(train).emptiest()).as("new accounts alone are not reliable").isNull();

        UUID regular = trustedUser();
        crowd.add(regular, new NewReading(train, "dadar", 5, 4, at("dadar")));
        crowd.add(regular, new NewReading(train, "dadar", 6, 2, at("dadar"), 5));
        CrowdService.TrainCrowd result = crowd.crowd(train);
        assertThat(result.coaches().get(4).level()).isGreaterThan(3);
        assertThat(result.emptiest()).isEqualTo(6);

        assertThatThrownBy(() -> crowd.add(regular, new NewReading(train, "dadar", 5, 1, at("virar"))))
                .isInstanceOf(ResponseStatusException.class);
    }

    private List<ReportView> feed() {
        return reports.feed("western", "dadar", null);
    }

    private ReportView platformIssue(UUID user, int platform, Position position) {
        return reports.submit(user, new NewReport(ReportType.PLATFORM_ISSUE, "western", "dadar", null, platform, null,
                "test", position));
    }

    private ReportView neverCame(UUID user, String train, Position position) {
        return reports.submit(user, new NewReport(ReportType.TRAIN_NOT_ARRIVED, "western", "dadar", train, null, null,
                null, position));
    }

    /** First train due at Dadar at least this many minutes from now. */
    private String trainDue(int minutes) {
        return network.departures("western", "dadar", 9 * 60 + 10 + minutes, 1).getFirst().serviceId();
    }
}
