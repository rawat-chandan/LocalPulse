package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.platform.PlatformService;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportView;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class PlatformTest extends IntegrationTest {

    @Autowired
    PlatformService platforms;
    @Autowired
    ReportService reports;

    @Test
    void oneTrustedPersonAlertsAndASecondConfirms() {
        say(trustedUser(), train(), 5);
        assertThat(platforms.changes("western", "dadar")).singleElement().satisfies(change -> {
            assertThat(change.platform()).isEqualTo(5);
            assertThat(change.confirmed()).isFalse();
            assertThat(change.destination()).isNotNull();
        });
        say(trustedUser(), train(), 5);
        assertThat(platforms.changes("western", "dadar").getFirst().confirmed()).isTrue();
        assertThat(platforms.changes("western", "andheri")).isEmpty();
    }

    @Test
    void theReportNamesTheTrain() {
        var due = network.departures("western", "dadar", 9 * 60 + 10, 1).getFirst();
        assertThat(say(trustedUser(), due.serviceId(), 5).train())
                .isEqualTo(new ReportView.Train(due.destination(), due.minute()));
        say(trustedUser(), null, 6);
        assertThat(reports.feed("western", "dadar", null)).extracting(ReportView::train)
                .containsExactlyInAnyOrder(new ReportView.Train(due.destination(), due.minute()), null);
    }

    @Test
    void newAccountsCannotSendPeopleToTheWrongPlatform() {
        for (int i = 0; i < 12; i++) {
            say(newUser(), train(), 7);
        }
        assertThat(platforms.changes("western", "dadar")).isEmpty();
    }

    @Test
    void theConfirmedPlatformWinsOverANewerClaim() {
        say(trustedUser(), train(), 5);
        say(trustedUser(), train(), 5);
        clock.advance(Duration.ofMinutes(1));
        say(trustedUser(), train(), 6);
        assertThat(platforms.changes("western", "dadar")).singleElement()
                .satisfies(change -> assertThat(change.platform()).isEqualTo(5));
    }

    @Test
    void itEndsWhenPeopleSaySoOrAfterHalfAnHour() {
        ReportView change = say(trustedUser(), train(), 5);
        for (int i = 0; i < 2; i++) {
            reports.vote(trustedUser(), change.id(), Stance.DENY, at("dadar"));
        }
        assertThat(platforms.changes("western", "dadar")).isEmpty();
        say(trustedUser(), null, 3);
        assertThat(platforms.changes("western", "dadar")).hasSize(1);
        clock.advance(Duration.ofMinutes(31));
        assertThat(platforms.changes("western", "dadar")).isEmpty();
    }

    @Test
    void thePlatformAndAStoppingTrainAreNeeded() {
        assertThatThrownBy(() -> reports.submit(newUser(), new NewReport(ReportType.PLATFORM_CHANGE, "western", "dadar",
                train(), null, null, null, at("dadar")))).isInstanceOf(ResponseStatusException.class);
        String fast = network.departures("western", "dadar", 9 * 60 + 10, 9).stream()
                .filter(train -> train.fast()).findFirst().orElseThrow().serviceId();
        assertThatThrownBy(() -> reports.submit(newUser(), new NewReport(ReportType.PLATFORM_CHANGE, "western", "vile-parle",
                fast, 2, null, null, at("vile-parle")))).isInstanceOf(ResponseStatusException.class);
    }

    private String train() {
        return network.departures("western", "dadar", 9 * 60 + 10, 1).getFirst().serviceId();
    }

    private ReportView say(UUID user, String train, int platform) {
        return reports.submit(user, new NewReport(ReportType.PLATFORM_CHANGE, "western", "dadar", train, platform, null,
                null, at("dadar")));
    }
}
