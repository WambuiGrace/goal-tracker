package com.techmas.goal_tracker.milestone;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Milestone API tests with a FAKE model: it never calls OCI, it just answers
// with whatever JSON the test gives it. Fast, free, and the same every time.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MilestoneApiTest {

    // The fake model. It implements ChatModel, the same type the real one has,
    // so MilestonePlanner can't tell the difference.
    static class FakeChatModel implements ChatModel {
        String answer;   // what the next call answers with

        @Override
        public ChatResponse call(Prompt prompt) {
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
        }
    }

    // @TestConfiguration: extra beans for these tests only.
    // This one puts our fake model in the app, where the real one would be.
    @TestConfiguration
    static class FakeAi {
        @Bean
        FakeChatModel chatModel() {
            return new FakeChatModel();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    FakeChatModel fakeModel;

    @Test
    @DisplayName("a good answer → 201, and 12 milestones saved in month order")
    void goodAnswer() throws Exception {
        String goal = createGoal();
        fakeModel.answer = milestonesJson(12);

        mvc.perform(post(goal + "/milestones"))
                .andExpect(status().isCreated())                          // 201
                .andExpect(jsonPath("$.length()").value(12))              // 12 of them
                .andExpect(jsonPath("$[0].month").value(1))               // January first
                .andExpect(jsonPath("$[0].title").value("Step 1"))
                .andExpect(jsonPath("$[0].done").value(false))            // not done yet
                .andExpect(jsonPath("$[11].month").value(12));            // December last

        // And they're really saved: GET finds the same 12.
        mvc.perform(get(goal + "/milestones"))
                .andExpect(jsonPath("$.length()").value(12));
    }

    @Test
    @DisplayName("only 11 milestones → 502, and nothing saved")
    void elevenMilestones() throws Exception {
        String goal = createGoal();
        fakeModel.answer = milestonesJson(11);

        mvc.perform(post(goal + "/milestones"))
                .andExpect(status().isBadGateway());                      // 502

        mvc.perform(get(goal + "/milestones"))
                .andExpect(jsonPath("$.length()").value(0));              // nothing saved
    }

    @Test
    @DisplayName("an answer that isn't JSON → 502")
    void notJson() throws Exception {
        String goal = createGoal();
        fakeModel.answer = "Sure! Here are some milestones for you...";

        mvc.perform(post(goal + "/milestones"))
                .andExpect(status().isBadGateway());                      // 502
    }

    @Test
    @DisplayName("planning the same goal twice → 409")
    void planTwice() throws Exception {
        String goal = createGoal();
        fakeModel.answer = milestonesJson(12);

        mvc.perform(post(goal + "/milestones")).andExpect(status().isCreated());   // 201
        mvc.perform(post(goal + "/milestones")).andExpect(status().isConflict());  // 409
    }

    // Creates a goal and returns its address, like /api/goals/1.
    private String createGoal() throws Exception {
        return mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Run a half marathon", "why": "To prove I can stick with something hard" }
                                """))
                .andReturn().getResponse().getHeader("Location");
    }

    // The JSON a model would send for this many milestones:
    // {"milestones":[{"month":1,"title":"Step 1"}, ... ]}
    private static String milestonesJson(int count) {
        String items = IntStream.rangeClosed(1, count)
                .mapToObj(m -> "{\"month\":" + m + ",\"title\":\"Step " + m + "\"}")
                .collect(Collectors.joining(","));
        return "{\"milestones\":[" + items + "]}";
    }
}