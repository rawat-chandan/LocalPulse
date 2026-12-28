package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.localpulse.common.ReportType;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;
import com.localpulse.delay.TrainStatusService;
import com.localpulse.integrity.ScheduleCheck;
import com.localpulse.network.ServiceDay;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

class LateTrainTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    CrowdService crowd;
    @Autowired
    TrainStatusService statuses;
    @Autowired
    ReportService reports;

    @Test
    void theDayChangesAtThreeAtNight() {
        ZoneId mumbai = ZoneId.of("Asia/Kolkata");
        LocalDate monday = LocalDate.of(2026, 6, 15);
        assertThat(ServiceDay.at(Instant.parse("2026-06-15T19:10:00Z"), mumbai)).isEqualTo(new ServiceDay(monday, 1480));
        assertThat(ServiceDay.at(Instant.parse("2026-06-15T21:29:00Z"), mumbai)).isEqualTo(new ServiceDay(monday, 1619));
        assertThat(ServiceDay.at(Instant.parse("2026-06-15T21:30:00Z"), mumbai))
                .isEqualTo(new ServiceDay(monday.plusDays(1), 180));
    }

    @Test
    void trainsLeaveTheCityUntilOne() throws Exception {
        for (Object[] end : new Object[][] {{"western", "churchgate"}, {"central", "csmt"}, {"harbour", "csmt"}}) {
            clock.set(START.withHour(22).withMinute(15));
            mvc.perform(get("/api/stations/" + end[1] + "/departures?line=" + end[0]))
                    .andExpect(jsonPath("$.length()").value(greaterThan(5)));
            clock.set(START.plusDays(1).withHour(0).withMinute(45));
            mvc.perform(get("/api/stations/" + end[1] + "/departures?line=" + end[0]))
                    .andExpect(jsonPath("$[-1:].minute").value(1500));
        }
    }

    @Test
    void aTrainAfterMidnightCanBeReported() {
        clock.set(START.plusDays(1).withHour(0).withMinute(32));
        var train = network.departures("western", "dadar", 1465, 9).stream()
                .filter(next -> next.minute() < 1472).findFirst().orElseThrow();
        crowd.add(trustedUser(), new NewReading(train.serviceId(), "dadar", 4, 2, at("dadar")));
        assertThat(crowd.crowd(train.serviceId()).coaches().get(3).level()).isEqualTo(2);
        assertThat(statuses.of(List.of(train.serviceId())).get(train.serviceId()).minutes()).isBetween(0, 10);
        assertThat(reports.submit(trustedUser(), new NewReport(ReportType.DELAY, "western", "dadar", train.serviceId(),
                null, 10, null, at("dadar"))).scheduleCheck()).isEqualTo(ScheduleCheck.Result.CONSISTENT);
    }
}
