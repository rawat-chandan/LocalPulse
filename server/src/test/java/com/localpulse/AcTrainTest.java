package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import com.localpulse.ac.AcTrainService;
import com.localpulse.ac.AcTrainService.AcTrain;
import com.localpulse.ac.AcTrainService.State;
import com.localpulse.common.ReportType;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AcTrainTest extends IntegrationTest {

    private static final int NOW = 9 * 60 + 10;

    @Autowired
    AcTrainService ac;
    @Autowired
    ReportService reports;
    @Autowired
    CrowdService crowd;

    @Test
    void aTrainNobodyMentionedIsUnknownNotOnTime() {
        assertThat(ac.next("western", "dadar", null)).isNotEmpty()
                .allSatisfy(train -> assertThat(train.state()).isEqualTo(State.UNKNOWN));
        assertThat(ac.next("harbour", "vashi", null)).isNotEmpty();
    }

    @Test
    void confirmedDelayShowsAndOneNewAccountDoesNot() {
        AcTrain next = upcoming();
        reports.submit(newUser(), late(next, 20));
        assertThat(find(next).state()).isEqualTo(State.UNKNOWN);
        reports.submit(trustedUser(), late(next, 20));
        reports.submit(trustedUser(), late(next, 20));
        assertThat(find(next).state()).isEqualTo(State.LATE);
        assertThat(find(next).late()).isEqualTo(20);
        assertThat(find(next).seenAt()).isEqualTo("Dadar");
    }

    @Test
    void seenOnTimeThenForgottenAfterAnHour() {
        AcTrain next = upcoming();
        clock.advance(Duration.ofMinutes(next.minute() - NOW));
        crowd.add(trustedUser(), new NewReading(next.serviceId(), "dadar", 1, 2, at("dadar")));
        assertThat(find(next).state()).isEqualTo(State.ON_TIME);
        clock.advance(Duration.ofMinutes(61));
        assertThat(ac.next("western", "dadar", null)).noneMatch(train -> train.state() == State.ON_TIME);
    }

    @Test
    void onlyTrainsThatGoThereAndAreStillToComeAreListed() {
        List<AcTrain> toBandra = ac.next("western", "kandivali", "bandra");
        assertThat(toBandra).isNotEmpty().allSatisfy(train -> {
            assertThat(train.direction()).isEqualTo("UP");
            assertThat(train.minute()).isGreaterThanOrEqualTo(NOW);
            assertThat(train.arrives()).isGreaterThan(train.minute());
        });
        assertThat(ac.next("western", "kandivali", "virar")).isNotEmpty()
                .allSatisfy(train -> assertThat(train.direction()).isEqualTo("DOWN"));

        AcTrain next = upcoming();
        clock.advance(Duration.ofMinutes(next.minute() - NOW + 1));
        assertThat(ac.next("western", "dadar", null)).noneMatch(train -> train.serviceId().equals(next.serviceId()));
        reports.submit(trustedUser(), late(next, 20));
        reports.submit(trustedUser(), late(next, 20));
        assertThat(find(next).late()).isEqualTo(20);
    }

    private AcTrain upcoming() {
        return ac.next("western", "dadar", null).stream().filter(train -> train.minute() >= NOW).findFirst().orElseThrow();
    }

    private AcTrain find(AcTrain wanted) {
        return ac.next("western", "dadar", null).stream().filter(train -> train.serviceId().equals(wanted.serviceId()))
                .findFirst().orElseThrow();
    }

    private NewReport late(AcTrain train, int minutes) {
        return new NewReport(ReportType.DELAY, "western", "dadar", train.serviceId(), null, minutes, null, at("dadar"));
    }
}
