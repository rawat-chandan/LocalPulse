package com.localpulse.integrity;

import java.util.List;

import com.localpulse.common.Stance;

import org.springframework.stereotype.Component;

/** Weighs both sides of a report. Pure logic: no database, no clock. */
@Component
public class ConsensusEngine {

    public record Vote(Stance stance, double weight, boolean established, boolean moderator) {
    }

    public record Flags(boolean confirmBurst, boolean denyBurst, boolean scheduleContradicted) {

        public static final Flags NONE = new Flags(false, false, false);
    }

    public enum Verdict {
        OPEN, DISPUTED, VERIFIED, REJECTED
    }

    public record Tally(double support, double oppose, Verdict verdict) {
    }

    private record Side(double weight, long established, boolean moderator) {

        /** One trusted commuter is never enough alone. A moderator is. */
        boolean backed() {
            return moderator || established >= 2;
        }
    }

    private static final double SCHEDULE_PENALTY = 0.5;
    private static final double DISPUTE_WEIGHT = 0.4;

    private final IntegrityProperties properties;

    public ConsensusEngine(IntegrityProperties properties) {
        this.properties = properties;
    }

    public Tally tally(List<Vote> votes, Flags flags) {
        Side confirm = side(votes, Stance.CONFIRM, flags.confirmBurst());
        Side deny = side(votes, Stance.DENY, flags.denyBurst());
        double support = confirm.weight() * (flags.scheduleContradicted() ? SCHEDULE_PENALTY : 1);
        double oppose = deny.weight();

        Verdict verdict = Verdict.OPEN;
        if (wins(support, oppose) && confirm.backed()) {
            verdict = Verdict.VERIFIED;
        } else if (wins(oppose, support) && deny.backed()) {
            verdict = Verdict.REJECTED;
        } else if (support >= DISPUTE_WEIGHT && oppose >= DISPUTE_WEIGHT) {
            verdict = Verdict.DISPUTED;
        }
        return new Tally(support, oppose, verdict);
    }

    private boolean wins(double side, double other) {
        return side - other >= properties.settleThreshold() && side >= 2 * other;
    }

    /** New accounts share one small cap however many there are, and count for nothing during a burst. */
    private Side side(List<Vote> votes, Stance stance, boolean burst) {
        double trusted = 0;
        double fresh = 0;
        long established = 0;
        boolean moderator = false;
        for (Vote vote : votes) {
            if (vote.stance() != stance) {
                continue;
            }
            if (vote.established()) {
                trusted += vote.weight();
                established++;
                moderator |= vote.moderator();
            } else {
                fresh += vote.weight();
            }
        }
        return new Side(trusted + (burst ? 0 : Math.min(fresh, properties.newAccountCap())), established, moderator);
    }
}
