package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.localpulse.boarding.ReservedCoaches;
import com.localpulse.boarding.ReservedCoaches.Kind;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

class ReservedCoachesTest extends IntegrationTest {

    @Autowired
    ReservedCoaches reserved;

    @Test
    void everySpotNamesItsClosestExit() {
        var guide = reserved.at("western", "dadar");
        assertThat(guide.spots()).extracting(ReservedCoaches.Spot::kind).contains(Kind.LADIES, Kind.DISABLED);
        assertThat(guide.spots()).allSatisfy(spot -> {
            int closest = guide.exits().stream().mapToInt(exit -> Math.abs(exit.coach() - spot.coach())).min().orElseThrow();
            assertThat(spot.walk()).isEqualTo(closest);
        });
        assertThat(guide.cityEnd()).isEqualTo("Churchgate");
        assertThat(guide.farEnd()).isEqualTo("Dahanu Road");
    }

    @Test
    void theEndsFollowTheLine() {
        assertThat(reserved.at("central", "dadar").cityEnd()).isEqualTo("CSMT");
        assertThat(reserved.at("central", "dadar").farEnd()).isEqualTo("Kasara or Khopoli");
        assertThat(reserved.at("central", "karjat").farEnd()).isEqualTo("Khopoli");
        assertThatThrownBy(() -> reserved.at("harbour", "virar")).isInstanceOf(ResponseStatusException.class);
    }
}
