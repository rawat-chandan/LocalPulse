package com.localpulse.trust;

import java.time.Duration;
import java.util.List;

/** Averages what people say on a scale of 1 to 4, weighted by trust and freshness. No database, no clock. */
public final class LevelMeter {

    /** @param weight trust of the person when they said it */
    public record Reading(int level, double weight, boolean established, Duration age) {
    }

    /** @param reliable at least one trusted person said so, not only new accounts */
    public record Level(Double value, int readings, boolean reliable) {
    }

    /** Older readings are not worth loading, they weigh less than a twentieth. */
    public static final Duration WINDOW = Duration.ofMinutes(45);
    private static final double FRESHNESS_MIN = 15;
    /** New accounts together add at most this much weight. */
    private static final double NEW_ACCOUNT_CAP = 0.1;

    private LevelMeter() {
    }

    public static Level of(List<Reading> readings) {
        double fresh = readings.stream().filter(reading -> !reading.established()).mapToDouble(LevelMeter::weigh).sum();
        double scale = fresh > NEW_ACCOUNT_CAP ? NEW_ACCOUNT_CAP / fresh : 1;
        double trusted = 0;
        double total = 0;
        double sum = 0;
        for (Reading reading : readings) {
            double weight = weigh(reading) * (reading.established() ? 1 : scale);
            total += weight;
            trusted += reading.established() ? weight : 0;
            sum += weight * reading.level();
        }
        return new Level(total > 0 ? Math.round(sum / total * 10) / 10.0 : null, readings.size(),
                trusted > NEW_ACCOUNT_CAP);
    }

    private static double weigh(Reading reading) {
        return reading.weight() * Math.exp(-reading.age().toSeconds() / 60.0 / FRESHNESS_MIN);
    }
}
