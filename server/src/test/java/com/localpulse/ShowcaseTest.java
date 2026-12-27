package com.localpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** What strangers can and cannot do on the public site. */
@ActiveProfiles("showcase")
@TestPropertySource(properties = {"localpulse.auth.moderator-phones=", "localpulse.web.origins=https://someone.github.io"})
class ShowcaseTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void phoneSignInIsOffEvenForTheDemoModerator() throws Exception {
        mvc.perform(post("/api/auth/otp").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"+919000000001\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.demoCode").doesNotExist());
        mvc.perform(post("/api/auth/verify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"+919000000001\",\"code\":\"123456\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void aGuestIsANewAccountWithoutPower() throws Exception {
        String body = mvc.perform(post("/api/auth/guest")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.moderator").value(false)).andExpect(jsonPath("$.established").value(false));
        assertThat(jdbc.sql("select count(*) from app_user where role = 'MODERATOR'").query(Integer.class).single()).isZero();
    }

    @Test
    void guestsPerAddressAreLimited() throws Exception {
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/guest")).andExpect(status().isOk());
        }
        mvc.perform(post("/api/auth/guest")).andExpect(status().isTooManyRequests());
    }

    @Test
    void onlyTheNamedSiteMayCallFromABrowser() throws Exception {
        mvc.perform(options("/api/reports").header("Origin", "https://someone.github.io")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "https://someone.github.io"));
        mvc.perform(options("/api/reports").header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
    }
}
