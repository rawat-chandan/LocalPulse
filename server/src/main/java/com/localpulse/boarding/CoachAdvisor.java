package com.localpulse.boarding;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.localpulse.crowd.CrowdService.CoachCrowd;

/**
 * Picks the coach to board. Pure logic: no database, no clock.
 *
 * <pre>
 * cost = walk / 11 + crowd / 3          lower is better
 * walk  = coaches between this one and the exit
 * crowd = level - 1, from 0 (seats free) to 3 (cannot board)
 * </pre>
 *
 * A coach nobody trusted has reported counts as middling, so silence is neither a plus nor a minus.
 */
final class CoachAdvisor {

    record Choice(CoachCrowd coach, int walk, double cost) {
    }

    private static final double LONGEST_WALK = 11;
    private static final double UNKNOWN_LEVEL = 2.5;
    /** From here on people are left on the platform, so no short walk makes up for it. */
    private static final double FULL_LEVEL = 3.5;
    private static final double FULL_PENALTY = 1;

    private CoachAdvisor() {
    }

    static Optional<Choice> best(List<CoachCrowd> coaches, String kind, List<Integer> exits) {
        return coaches.stream()
                .filter(coach -> coach.kind().equals(kind))
                .map(coach -> weigh(coach, exits))
                .min(Comparator.comparingDouble(Choice::cost).thenComparing(Choice::walk)
                        .thenComparing(choice -> choice.coach().position()));
    }

    private static Choice weigh(CoachCrowd coach, List<Integer> exits) {
        int walk = exits.stream().mapToInt(exit -> Math.abs(exit - coach.position())).min().orElse(0);
        double level = coach.reliable() ? coach.level() : UNKNOWN_LEVEL;
        return new Choice(coach, walk,
                walk / LONGEST_WALK + (level - 1) / 3 + (level >= FULL_LEVEL ? FULL_PENALTY : 0));
    }
}
