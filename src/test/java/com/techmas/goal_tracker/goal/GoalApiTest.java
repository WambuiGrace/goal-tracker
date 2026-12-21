package com.techmas.goal_tracker.goal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// API tests. These start the whole app (with an in-memory database)
// and send real HTTP requests to it, without opening a port.

// @SpringBootTest:        start the whole app before running these tests.
// @AutoConfigureMockMvc:  set up MockMvc, the tool that sends the requests.
// @Transactional:         undo each test's database changes when it finishes,
//                         so tests can't affect each other.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GoalApiTest {

    // MockMvc plays the part curl played: it sends a request and lets us
    // check the answer. @Autowired asks Spring to hand it to us.
    @Autowired
    MockMvc mvc;

    @Test
    @DisplayName("POST a goal → 201, and it has an id")
    void createGoal() throws Exception {
        // Act: the same request as the first curl on Day 7.
        // The text between the triple quotes is the JSON we send.
        mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Run a half marathon" }
                                """))
                // Assert: each andExpect checks one thing about the answer.
                .andExpect(status().isCreated())                                         // 201
                .andExpect(header().string("Location", containsString("/api/goals/")))   // where it lives
                .andExpect(jsonPath("$.id").isNumber())                                  // it got an id
                .andExpect(jsonPath("$.title").value("Run a half marathon"));
    }

    @Test
    @DisplayName("empty title → 400 that says why")
    void emptyTitle() throws Exception {
        // A title of only spaces: @NotBlank should refuse it.
        mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "   " }
                                """))
                .andExpect(status().isBadRequest())                                      // 400
                // The message from NewGoal, delivered by ValidationErrors.
                .andExpect(jsonPath("$.errors.title").value("title can't be empty"));
    }

    @Test
    @DisplayName("a goal that doesn't exist → 404")
    void missingGoal() throws Exception {
        mvc.perform(get("/api/goals/999999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("checking in twice in one week → 409")
    void doubleCheckIn() throws Exception {
        // Arrange: create a goal, and keep the address it was given
        // (something like /api/goals/1) from the Location header.
        String location = mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Read 12 books" }
                                """))
                .andReturn().getResponse().getHeader("Location");

        String checkIn = """
                { "onTrack": true }
                """;

        // The first check-in this week works: 201.
        mvc.perform(post(location + "/check-ins").contentType(MediaType.APPLICATION_JSON).content(checkIn))
                .andExpect(status().isCreated());

        // The second one, same goal, same week: 409 Conflict.
        mvc.perform(post(location + "/check-ins").contentType(MediaType.APPLICATION_JSON).content(checkIn))
                .andExpect(status().isConflict());

        // And progress counts exactly one check-in, not two.
        mvc.perform(get(location + "/progress"))
                .andExpect(jsonPath("$.currentStreak").value(1))
                .andExpect(jsonPath("$.checkedInThisWeek").value(true));
    }
}