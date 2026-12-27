package com.localpulse.integrity;

import static com.localpulse.common.Stance.CONFIRM;
import static com.localpulse.common.Stance.DENY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.localpulse.common.Stance;
import com.localpulse.integrity.ConsensusEngine.Flags;
import com.localpulse.integrity.ConsensusEngine.Verdict;
import com.localpulse.integrity.ConsensusEngine.Vote;

import org.junit.jupiter.api.Test;

class ConsensusEngineTest {

    private final ConsensusEngine engine = new ConsensusEngine(properties(0.3));

    @Test
    void tenThousandNewAccountsCannotSettleAnything() {
        var tally = engine.tally(Collections.nCopies(10_000, fresh(CONFIRM)), Flags.NONE);
        assertThat(tally.support()).isEqualTo(0.3);
        assertThat(tally.verdict()).isEqualTo(Verdict.OPEN);
    }

    @Test
    void capMustStayBelowTheThreshold() {
        assertThatThrownBy(() -> properties(1.0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void twoTrustedUsersOutvoteACrowdOfNewAccounts() {
        List<Vote> votes = new ArrayList<>(Collections.nCopies(500, fresh(CONFIRM)));
        votes.add(trusted(DENY, 0.75));
        votes.add(trusted(DENY, 0.75));
        assertThat(engine.tally(votes, Flags.NONE).verdict()).isEqualTo(Verdict.REJECTED);
    }

    @Test
    void oneTrustedUserIsNotEnoughButAModeratorIs() {
        List<Vote> votes = new ArrayList<>(Collections.nCopies(100, fresh(CONFIRM)));
        votes.add(trusted(CONFIRM, 0.95));
        assertThat(engine.tally(votes, Flags.NONE).verdict()).isEqualTo(Verdict.OPEN);
        assertThat(engine.tally(List.of(new Vote(CONFIRM, 1, true, true)), Flags.NONE).verdict())
                .isEqualTo(Verdict.VERIFIED);
    }

    @Test
    void trustedUsersWhoDisagreeMakeItDisputed() {
        var votes = List.of(trusted(CONFIRM, 0.7), trusted(CONFIRM, 0.7), trusted(DENY, 0.7));
        assertThat(engine.tally(votes, Flags.NONE).verdict()).isEqualTo(Verdict.DISPUTED);
    }

    @Test
    void burstSilencesNewAccountsButNotTrustedOnes() {
        List<Vote> votes = new ArrayList<>(Collections.nCopies(50, fresh(CONFIRM)));
        votes.add(trusted(CONFIRM, 0.6));
        votes.add(trusted(CONFIRM, 0.6));
        var tally = engine.tally(votes, new Flags(true, false, false));
        assertThat(tally.support()).isEqualTo(1.2);
        assertThat(tally.verdict()).isEqualTo(Verdict.VERIFIED);
    }

    @Test
    void timetableContradictionHalvesSupport() {
        var votes = List.of(trusted(CONFIRM, 0.6), trusted(CONFIRM, 0.6));
        assertThat(engine.tally(votes, new Flags(false, false, true)).verdict()).isEqualTo(Verdict.OPEN);
    }

    private static Vote fresh(Stance stance) {
        return new Vote(stance, 0.02, false, false);
    }

    private static Vote trusted(Stance stance, double weight) {
        return new Vote(stance, weight, true, false);
    }

    private static IntegrityProperties properties(double cap) {
        return new IntegrityProperties(800, 1000, 120, Duration.ofMinutes(5), 8, 0.7, cap, 1.0);
    }
}
