package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;

import com.localpulse.common.ReportType;
import com.localpulse.common.Stance;
import com.localpulse.report.NewReport;
import com.localpulse.report.ReportService;
import com.localpulse.report.ReportView;
import com.localpulse.water.WaterService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class WaterTest extends IntegrationTest {

    @Autowired
    WaterService water;
    @Autowired
    ReportService reports;

    @Test
    void confirmedWaterWarnsTheStationsAround() {
        confirmed("sion", 2);
        var line = water.on("central");
        assertThat(line.spots()).singleElement().satisfies(spot -> assertThat(spot.confirmed()).isTrue());
        assertThat(line.mayStop()).containsExactly("dadar", "matunga", "sion", "kurla", "vidyavihar");
        assertThat(water.on("western").spots()).isEmpty();
    }

    @Test
    void waterAtASharedStationWarnsBothLines() {
        confirmed("kurla", 3);
        assertThat(water.on("harbour").mayStop()).contains("gtb-nagar", "kurla", "chembur");
    }

    @Test
    void waterAtAForkWarnsBothBranchesAndWaterOnOneOnlyThat() {
        confirmed("kalyan", 3);
        assertThat(water.on("central").mayStop())
                .containsExactly("dombivli", "thakurli", "kalyan", "shahad", "ambivli", "vithalwadi", "ulhasnagar");
        clock.advance(Duration.ofMinutes(1));
        assertThat(levelNow("karjat")).isEqualTo(3);
        clock.advance(Duration.ofHours(12));
        confirmed("asangaon", 2);
        clock.advance(Duration.ofMinutes(1));
        assertThat(levelNow("kasara")).isEqualTo(2);
        assertThat(levelNow("karjat")).isZero();
    }

    @Test
    void waterBesideTheTracksHoldsNoTrains() {
        confirmed("sion", 1);
        assertThat(water.on("central").spots()).hasSize(1);
        assertThat(water.on("central").mayStop()).isEmpty();
    }

    @Test
    void fakeFloodIsNotShownAndOneTrustedVoiceIsUnconfirmed() {
        for (int i = 0; i < 12; i++) {
            report(newUser(), "sion", 3);
        }
        assertThat(water.on("central").spots()).isEmpty();
        report(trustedUser(), "kurla", 2);
        assertThat(water.on("central").spots()).singleElement()
                .satisfies(spot -> assertThat(spot.confirmed()).isFalse());
        assertThat(water.on("central").mayStop()).isEmpty();
    }

    @Test
    void risingWaterIsANewClaimAndTheWorstLevelShows() {
        confirmed("sion", 1);
        confirmed("sion", 3);
        assertThat(water.on("central").spots()).singleElement()
                .satisfies(spot -> assertThat(spot.level()).isEqualTo(3));
    }

    @Test
    void theForecastSeesWaterOnlyWhileItIsThere() {
        ReportView flood = confirmed("sion", 2);
        assertThat(levelNow()).isZero();
        clock.advance(Duration.ofMinutes(1));
        assertThat(levelNow()).isEqualTo(2);
        for (int i = 0; i < 2; i++) {
            reports.vote(trustedUser(), flood.id(), Stance.DENY, at("sion"));
        }
        clock.advance(Duration.ofMinutes(1));
        assertThat(levelNow()).isZero();
        assertThat(water.on("central").spots()).isEmpty();
    }

    @Test
    void levelBelongsToWaterReportsOnly() {
        assertThatThrownBy(() -> report(newUser(), "sion", null)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> reports.submit(newUser(), new NewReport(ReportType.MEGA_BLOCK, "central", "sion", null,
                null, null, null, at("sion"), 2))).isInstanceOf(ResponseStatusException.class);
    }

    private int levelNow() {
        return levelNow("dadar");
    }

    private int levelNow(String station) {
        return jdbc.sql("select coalesce((select level from water_before('central', ?, ?)), 0)")
                .params(station, java.sql.Timestamp.from(clock.instant())).query(Integer.class).single();
    }

    private ReportView confirmed(String station, int level) {
        report(trustedUser(), station, level);
        return report(trustedUser(), station, level);
    }

    private ReportView report(UUID user, String station, Integer level) {
        return reports.submit(user, new NewReport(ReportType.WATERLOGGING, "central", station, null, null, null, null,
                at(station), level));
    }
}
