package com.localpulse.report;

import java.time.Duration;
import java.time.Instant;

/** Order of the feed: how believable, how serious, how fresh. */
final class Ranking {

    /** Imaginary opposing weight, so one weak confirmation does not look like certainty. */
    private static final double DOUBT = 0.4;
    private static final double SUSPICIOUS_FACTOR = 0.2;

    private Ranking() {
    }

    static double credibility(Report report) {
        return report.getSupport() / (report.getSupport() + report.getOppose() + DOUBT);
    }

    static double priority(Report report, Instant now) {
        double age = Duration.between(report.getCreatedAt(), now).toSeconds();
        double freshness = Math.exp(-age / report.getType().lifetime().toSeconds());
        boolean suspicious = report.isConfirmBurst() && report.getStatus() != ReportStatus.VERIFIED;
        return credibility(report) * report.getType().severity() * freshness * (suspicious ? SUSPICIOUS_FACTOR : 1);
    }
}
