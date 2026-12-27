package com.localpulse.report;

import com.localpulse.integrity.ConsensusEngine;

/**
 * The working behind a report's status.
 *
 * @param onBoard         people whose crowd reading shows the train did come; they count as denials
 * @param scheduleHalved  the timetable contradicts the claim, so support counts half
 * @param leadNeeded      how far one side has to be ahead
 * @param trustedNeeded   how many trusted commuters that side needs, unless a moderator is on it
 */
public record Explanation(ReportStatus status, Side confirm, Side deny, int onBoard, boolean scheduleHalved,
        double support, double oppose, double leadNeeded, int trustedNeeded) {

    /**
     * @param fresh       new accounts on this side
     * @param freshWeight what all of them add together, after the cap
     * @param ignored     answers that failed the location check
     * @param burst       flagged as a sudden rush of new accounts, so those add nothing
     */
    public record Side(long trusted, double trustedWeight, long fresh, double freshWeight, long ignored,
            boolean burst, boolean moderator) {

        static Side of(ConsensusEngine.Side side, long ignored, boolean burst) {
            return new Side(side.established(), round(side.weight() - side.freshWeight()), side.fresh(),
                    round(side.freshWeight()), ignored, burst, side.moderator());
        }
    }

    static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
