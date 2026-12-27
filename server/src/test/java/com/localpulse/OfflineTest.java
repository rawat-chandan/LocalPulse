package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.integrity.LocationCheck;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportView;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class OfflineTest extends IntegrationTest {

    @Autowired
    ReportService reports;

    @Test
    void aLateReportStartsAndEndsByItsOwnTime() {
        Instant made = clock.instant();
        clock.advance(Duration.ofMinutes(40));
        ReportView report = send(trustedUser(), "dadar", made);
        assertThat(report.createdAt()).isEqualTo(made);
        assertThat(report.expiresAt()).isEqualTo(made.plus(Duration.ofMinutes(45)));
        clock.advance(Duration.ofMinutes(6));
        assertThat(reports.feed("western", "dadar", null)).isEmpty();
        assertThatThrownBy(() -> send(trustedUser(), "dadar", made)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void aPhoneClockThatRunsAheadGainsNothing() {
        assertThat(send(newUser(), "dadar", clock.instant().plusSeconds(3600)).createdAt()).isEqualTo(clock.instant());
    }

    @Test
    void sendingFromFurtherDownTheLineIsNotCheating() {
        UUID user = trustedUser();
        Instant atDadar = clock.instant();
        clock.advance(Duration.ofMinutes(40));
        assertThat(send(user, "borivali", null).mine().locationCheck()).isEqualTo(LocationCheck.Result.NEAR);
        assertThat(send(user, "dadar", atDadar).mine().locationCheck()).isEqualTo(LocationCheck.Result.NEAR);
        clock.advance(Duration.ofMinutes(1));
        assertThat(send(user, "borivali", null).mine().locationCheck()).isEqualTo(LocationCheck.Result.NEAR);
        // Being at two far places at the same time still is.
        assertThat(send(user, "churchgate", clock.instant().minusSeconds(60)).mine().locationCheck())
                .isEqualTo(LocationCheck.Result.IMPOSSIBLE_TRAVEL);
    }

    @Test
    void aLateReportDoesNotReopenWhatIsOver() {
        Instant made = clock.instant();
        send(trustedUser(), "dadar", null);
        ReportView report = send(trustedUser(), "dadar", null);
        clock.advance(Duration.ofMinutes(5));
        for (int i = 0; i < 2; i++) {
            reports.vote(trustedUser(), report.id(), Stance.DENY, at("dadar"));
        }
        UUID late = trustedUser();
        assertThatThrownBy(() -> send(late, "dadar", made)).isInstanceOf(ResponseStatusException.class);
        clock.advance(Duration.ofMinutes(1));
        assertThat(send(late, "dadar", null).confirmations()).isEqualTo(1);
    }

    @Test
    void sendingTwiceCountsOnce() {
        UUID user = trustedUser();
        Instant made = clock.instant();
        clock.advance(Duration.ofMinutes(3));
        send(user, "dadar", made);
        assertThat(send(user, "dadar", made).confirmations()).isEqualTo(1);
    }

    private ReportView send(UUID user, String station, Instant madeAt) {
        return reports.submit(user, new NewReport(ReportType.DELAY, "western", station, null, null, 10, null, at(station),
                null, madeAt));
    }
}
