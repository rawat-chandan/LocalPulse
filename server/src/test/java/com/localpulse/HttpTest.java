package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

class HttpTest extends IntegrationTest {

    private static final String PHONE = "+919876543210";

    @Autowired
    MockMvc mvc;
    @Autowired
    Inbox inbox;

    @Test
    void signUpByOtpThenReport() throws Exception {
        String token = signIn(PHONE);
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustScore").value(2))
                .andExpect(jsonPath("$.established").value(false));

        var position = at("dadar");
        send("/api/reports", """
                {"type":"PLATFORM_ISSUE","lineId":"western","stationId":"dadar","platform":6,"note":"Broken bench",
                 "position":{"lat":%s,"lon":%s,"accuracyM":10}}
                """.formatted(position.lat(), position.lon()), token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mine.counted").value(true));
        mvc.perform(get("/api/reports").param("line", "western")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void phoneNumberIsNeverStored() throws Exception {
        signIn(PHONE);
        String row = jdbc.sql("select app_user::text from app_user").query(String.class).single();
        assertThat(row).doesNotContain("9876543210");
    }

    @Test
    void codeWorksOnceAndGuessingIsLimited() throws Exception {
        send("/api/auth/otp", "{\"phone\":\"%s\"}".formatted(PHONE), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.demoCode").doesNotExist());
        String code = inbox.codes.get(PHONE);
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            verify(PHONE, wrong).andExpect(status().isBadRequest());
        }
        verify(PHONE, code).andExpect(status().isBadRequest());
    }

    @Test
    void otpRequestsAreRateLimited() throws Exception {
        for (int i = 0; i < 3; i++) {
            send("/api/auth/otp", "{\"phone\":\"%s\"}".formatted(PHONE), null).andExpect(status().isOk());
        }
        send("/api/auth/otp", "{\"phone\":\"%s\"}".formatted(PHONE), null).andExpect(status().isTooManyRequests());
    }

    @Test
    void moderatorPhoneGetsFullTrust() throws Exception {
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + signIn("+919000000001")))
                .andExpect(jsonPath("$.moderator").value(true))
                .andExpect(jsonPath("$.trustScore").value(100));
    }

    @Test
    void writingNeedsASignIn() throws Exception {
        send("/api/reports", "{}", null).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/lines")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/stream").param("line", "nope")).andExpect(status().isNotFound());
    }

    private String signIn(String phone) throws Exception {
        send("/api/auth/otp", "{\"phone\":\"%s\"}".formatted(phone), null).andExpect(status().isOk());
        String body = verify(phone, inbox.codes.get(phone)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions verify(String phone, String code) throws Exception {
        return send("/api/auth/verify", "{\"phone\":\"%s\",\"code\":\"%s\"}".formatted(phone, code), null);
    }

    private ResultActions send(String path, String json, String token) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(token == null ? request : request.header("Authorization", "Bearer " + token));
    }

    @Test
    void lastTrainsLeaveToEachEnd() throws Exception {
        assertThat(network.lastTrains("western", "dadar")).extracting(train -> train.destination())
                .containsExactlyInAnyOrder("Churchgate", "Virar", "Dahanu Road");
        assertThat(network.lastTrains("western", "dadar")).allSatisfy(last ->
                assertThat(network.departures("western", "dadar", last.minute() + 1, 50))
                        .noneMatch(train -> train.destination().equals(last.destination())));
        assertThat(network.lastTrains("western", "dahanu-road")).hasSize(1);
        mvc.perform(get("/api/stations/dadar/last-trains?line=western")).andExpect(status().isOk());
    }

    @Test
    void lateReportKeepsItsOwnTimeOverHttp() throws Exception {
        String token = signIn(PHONE);
        var position = at("dadar");
        String madeAt = clock.instant().minusSeconds(600).toString();
        send("/api/reports", """
                {"type":"DELAY","lineId":"western","stationId":"dadar","delayMinutes":10,"madeAt":"%s",
                 "position":{"lat":%s,"lon":%s,"accuracyM":10}}
                """.formatted(madeAt, position.lat(), position.lon()), token)
                .andExpect(status().isOk()).andExpect(jsonPath("$.createdAt").value(madeAt));
    }
}
