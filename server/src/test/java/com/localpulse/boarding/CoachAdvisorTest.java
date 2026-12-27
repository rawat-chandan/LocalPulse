package com.localpulse.boarding;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.localpulse.crowd.CrowdService.CoachCrowd;

import org.junit.jupiter.api.Test;

class CoachAdvisorTest {

    @Test
    void withoutCrowdReportsTheShortestWalkWins() {
        assertThat(pick(List.of(silent(1), silent(5), silent(9)), 8)).isEqualTo(9);
    }

    @Test
    void anEmptierCoachIsWorthAShortWalk() {
        assertThat(pick(List.of(seen(5, 3), seen(6, 1.5)), 5)).isEqualTo(6);
    }

    @Test
    void aSmallDifferenceIsNotWorthTheWholePlatform() {
        assertThat(pick(List.of(seen(1, 2), seen(12, 2.5)), 12)).isEqualTo(12);
    }

    @Test
    void aFullCoachLosesEvenRightAtTheExit() {
        assertThat(pick(List.of(seen(1, 3), seen(12, 4)), 12)).isEqualTo(1);
    }

    @Test
    void untrustedReadingsAreNotBelieved() {
        var claimedEmpty = new CoachCrowd(1, "GENERAL", 1.0, 5, false);
        assertThat(pick(List.of(claimedEmpty, silent(12)), 12)).isEqualTo(12);
    }

    @Test
    void onlyTheAskedKindIsOffered() {
        var ladies = new CoachCrowd(2, "LADIES", null, 0, false);
        assertThat(CoachAdvisor.best(List.of(silent(1), ladies), "LADIES", List.of(1)).orElseThrow().coach().position())
                .isEqualTo(2);
        assertThat(CoachAdvisor.best(List.of(silent(1)), "LADIES", List.of(1))).isEmpty();
    }

    private static int pick(List<CoachCrowd> coaches, int exit) {
        return CoachAdvisor.best(coaches, "GENERAL", List.of(exit)).orElseThrow().coach().position();
    }

    private static CoachCrowd seen(int position, double level) {
        return new CoachCrowd(position, "GENERAL", level, 2, true);
    }

    private static CoachCrowd silent(int position) {
        return new CoachCrowd(position, "GENERAL", null, 0, false);
    }
}
