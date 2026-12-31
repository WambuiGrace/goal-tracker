package com.techmas.goal_tracker.coach;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// No fake model here: AI is off, like in the normal test setup.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NudgeOffTest {

    @Autowired
    MockMvc mvc;

    @Test
    @DisplayName("AI switched off → still a nudge, from the fallback")
    void aiOff() throws Exception {
        String goal = mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Run a half marathon" }
                                """))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(get(goal + "/nudge"))
                .andExpect(status().isOk())                                      // 200, not 503
                .andExpect(jsonPath("$.source").value("fallback"))
                .andExpect(jsonPath("$.nudge").value("You haven't checked in yet. Check in this week to start your streak."));
    }
}
