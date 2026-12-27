package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.localpulse.boarding.BoardingService;
import com.localpulse.boarding.BoardingService.Kind;
import com.localpulse.crowd.CrowdService;
import com.localpulse.crowd.NewReading;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

class BoardingTest extends IntegrationTest {

    @Autowired
    BoardingService boarding;
    @Autowired
    CrowdService crowd;
    @Autowired
    MockMvc mvc;

    @Test
    void suggestionFollowsTheExitThenTheCrowd() {
        String train = downTrain();
        var quiet = boarding.suggest(train, "dadar", "andheri", "far", Kind.GENERAL);
        assertThat(quiet.exits()).hasSize(3);
        assertThat(quiet.crowdKnown()).isFalse();
        assertThat(quiet.walk()).isLessThanOrEqualTo(2);

        UUID regular = trustedUser();
        crowd.add(regular, new NewReading(train, "dadar", quiet.coach(), 4, at("dadar")));
        var full = boarding.suggest(train, "dadar", "andheri", "far", Kind.GENERAL);
        assertThat(full.coach()).isNotEqualTo(quiet.coach());
    }

    @Test
    void trainMustGoThere() {
        String train = downTrain();
        assertThatThrownBy(() -> boarding.suggest(train, "dadar", "churchgate", null, Kind.GENERAL))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> boarding.suggest(train, "dadar", "thane", null, Kind.GENERAL))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> boarding.suggest(train, "dadar", "andheri", "nowhere", Kind.GENERAL))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void worksOverHttpWithoutSigningIn() throws Exception {
        String url = "/api/trains/" + downTrain() + "/coach?from=dadar&to=andheri&kind=";
        mvc.perform(get(url + "LADIES")).andExpect(status().isOk());
        mvc.perform(get(url + "NONSENSE")).andExpect(status().isBadRequest());
    }

    private String downTrain() {
        return network.departures("western", "dadar", 9 * 60 + 10, 6).stream()
                .filter(train -> train.direction().equals("DOWN")).findFirst().orElseThrow().serviceId();
    }
}
