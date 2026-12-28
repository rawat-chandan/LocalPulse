package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import com.localpulse.common.ReportType;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.delay.TrainStatusService;
import com.localpulse.delay.TrainStatusService.State;
import com.localpulse.journey.JourneyService;
import com.localpulse.journey.JourneyService.Option;
import com.localpulse.journey.JourneyService.Source;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

/** No delay model runs here, so only the timetable and commuters decide. */
class JourneyTest extends IntegrationTest {

    @Autowired
    JourneyService journeys;
    @Autowired
    TrainStatusService statuses;
    @Autowired
    ReportService reports;
    @Autowired
    CrowdService crowd;

    @Test
    void aFastTrainOvertakesASlowOne() {
        List<Option> options = journeys.options("western", "dadar", "borivali");
        assertThat(options).isSortedAccordingTo((a, b) -> Integer.compare(a.arrives(), b.arrives()));
        Option first = options.getFirst();
        assertThat(options).anyMatch(Option::fast).anyMatch(option -> !option.fast());
        assertThat(first.source()).isEqualTo(Source.TIMETABLE);
    }

    @Test
    void aLateFastTrainLosesToASlowOne() {
        Option fast = journeys.options("western", "dadar", "borivali").stream().filter(Option::fast).findFirst().orElseThrow();
        late(fast.serviceId(), 45);
        List<Option> options = journeys.options("western", "dadar", "borivali");
        Option after = options.stream().filter(option -> option.serviceId().equals(fast.serviceId())).findFirst().orElse(null);
        assertThat(options.getFirst().serviceId()).isNotEqualTo(fast.serviceId());
        if (after != null) {
            assertThat(after.source()).isEqualTo(Source.REPORTS);
            assertThat(after.arrives()).isEqualTo(fast.arrives() + 45);
        }
    }

    @Test
    void cancelledTrainsAreLeftOutAndUnconfirmedReportsChangeNothing() {
        String next = journeys.options("western", "dadar", "borivali").getFirst().serviceId();
        reports.submit(newUser(), about(ReportType.CANCELLED, next, null));
        assertThat(journeys.options("western", "dadar", "borivali").getFirst().serviceId()).isEqualTo(next);
        reports.submit(trustedUser(), about(ReportType.CANCELLED, next, null));
        reports.submit(trustedUser(), about(ReportType.CANCELLED, next, null));
        assertThat(journeys.options("western", "dadar", "borivali")).noneMatch(option -> option.serviceId().equals(next));
        assertThat(statuses.of(List.of(next)).get(next).state()).isEqualTo(State.CANCELLED);
    }

    @Test
    void someoneOnBoardShowsWhereTheTrainIsAndSilenceIsNotOnTime() {
        var train = network.departures("western", "dadar", 9 * 60 + 10, 1).getFirst();
        assertThat(statuses.of(List.of(train.serviceId()))).isEmpty();
        clock.advance(Duration.ofMinutes(train.minute() - (9 * 60 + 10) + 2));
        crowd.add(trustedUser(), new NewReading(train.serviceId(), "dadar", 1, 2, at("dadar")));
        assertThat(statuses.of(List.of(train.serviceId())).get(train.serviceId()).state()).isEqualTo(State.ON_TIME);
        assertThat(statuses.of(List.of(train.serviceId())).get(train.serviceId()).minutes()).isEqualTo(2);
    }

    @Test
    void smallStationsGetOnlySlowTrains() {
        assertThat(journeys.options("western", "dadar", "vile-parle")).isNotEmpty().noneMatch(Option::fast);
        assertThatThrownBy(() -> journeys.options("western", "dadar", "dadar")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void trainsRunToTheBranchesAndNotFromOneToAnother() {
        assertThat(journeys.options("western", "dadar", "palghar")).isNotEmpty();
        assertThat(journeys.options("central", "dadar", "kasara")).isNotEmpty();
        assertThat(journeys.options("central", "khopoli", "kalyan")).isNotEmpty();
        assertThat(journeys.options("harbour", "csmt", "goregaon")).isNotEmpty();
        assertThat(journeys.options("central", "kasara", "khopoli")).isEmpty();
        assertThat(network.line("central").routes()).extracting(route -> route.getLast().id())
                .containsExactly("kasara", "khopoli");
        // Every train passes its stops in time order.
        assertThat(jdbc.sql("""
                select count(*) from service_stop a join service_stop b on b.service_id = a.service_id and b.seq = a.seq + 1
                where b.minute <= a.minute
                """).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("select max(minute) from service_stop").query(Integer.class).single()).isLessThan(1620);
    }

    private void late(String train, int minutes) {
        reports.submit(trustedUser(), about(ReportType.DELAY, train, minutes));
        reports.submit(trustedUser(), about(ReportType.DELAY, train, minutes));
    }

    private NewReport about(ReportType type, String train, Integer minutes) {
        return new NewReport(type, "western", "dadar", train, null, minutes, null, at("dadar"));
    }
}
