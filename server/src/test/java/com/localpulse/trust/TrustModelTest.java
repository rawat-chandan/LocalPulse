package com.localpulse.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class TrustModelTest {

    private final TrustModel model = new TrustModel(
            new TrustProperties(0.02, 8, 2, 3, Duration.ofDays(90), 3, 0.1));

    @Test
    void newAccountSitsAtTheFloor() {
        assertThat(model.weight(0, 0)).isEqualTo(0.02);
    }

    @Test
    void weightGrowsWithAccurateHistoryButNeverPassesOne() {
        double previous = 0;
        for (int correct = 0; correct <= 500; correct += 5) {
            double weight = model.weight(correct, 0);
            assertThat(weight).isGreaterThan(previous).isLessThan(1);
            previous = weight;
        }
        assertThat(model.weight(30, 0)).isGreaterThan(0.7);
    }

    @Test
    void mostlyWrongAccountHasNoWeight() {
        assertThat(model.weight(1, 4)).isZero();
        assertThat(model.weight(0, 2)).isZero();
    }

    @Test
    void guessingEarnsNothing() {
        assertThat(model.weight(50, 50)).isEqualTo(0.02);
    }

    @Test
    void oldHistoryFades() {
        assertThat(model.decay(10, Duration.ofDays(90))).isCloseTo(5, within(1e-9));
        assertThat(model.decay(10, Duration.ZERO)).isEqualTo(10);
    }
}
