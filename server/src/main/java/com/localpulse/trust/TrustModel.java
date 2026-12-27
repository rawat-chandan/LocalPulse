package com.localpulse.trust;

import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * Turns a user's history into a weight from 0 to 1.
 *
 * <pre>
 * accuracy   = (correct + 1) / (correct + wrong + 2)
 * confidence = n / (n + K),  n = correct + wrong
 * weight     = floor + (1 - floor) * confidence * max(0, 2 * accuracy - 1)
 * </pre>
 *
 * A new account has no confidence, so it sits at the floor. Being right half of the time is no better
 * than guessing, so accuracy only starts to help above one half. An account that is mostly wrong drops to 0.
 */
@Component
public class TrustModel {

    private final TrustProperties properties;

    public TrustModel(TrustProperties properties) {
        this.properties = properties;
    }

    public double weight(double correct, double wrong) {
        double n = correct + wrong;
        double accuracy = (correct + 1) / (n + 2);
        if (n >= 1 && accuracy < 0.5) {
            return 0;
        }
        double confidence = n / (n + properties.confidenceConstant());
        double floor = properties.newAccountWeight();
        return floor + (1 - floor) * confidence * Math.max(0, 2 * accuracy - 1);
    }

    public double decay(double value, Duration age) {
        double halfLives = Math.max(0, age.toSeconds()) / (double) properties.halfLife().toSeconds();
        return value * Math.pow(0.5, halfLives);
    }
}
