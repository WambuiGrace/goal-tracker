package com.techmas.goal_tracker.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "APP_PASSWORD=test-password")
@AutoConfigureMockMvc
class PasswordTest {

    @Autowired
    MockMvc mvc;

    @Test
    @DisplayName("no password → 401, for pages and the API")
    void noPassword() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"));
        mvc.perform(get("/api/goals")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("wrong or unreadable password → 401")
    void wrongPassword() throws Exception {
        mvc.perform(get("/api/goals").with(request -> {
            request.addHeader("Authorization", "Basic not-base64!");
            return request;
        })).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/goals").headers(basic("wrong"))).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("right password → in")
    void rightPassword() throws Exception {
        mvc.perform(get("/api/goals").headers(basic("test-password"))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("a form sent from another website → 403, even with the password")
    void otherWebsite() throws Exception {
        mvc.perform(post("/goals").headers(basic("test-password"))
                        .header("Sec-Fetch-Site", "cross-site").param("title", "Not mine"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("the health check needs no password, but other actuator addresses do")
    void healthIsOpen() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    private static org.springframework.http.HttpHeaders basic(String password) {
        var headers = new org.springframework.http.HttpHeaders();
        headers.setBasicAuth("me", password);
        return headers;
    }
}
