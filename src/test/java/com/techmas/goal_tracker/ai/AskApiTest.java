package com.techmas.goal_tracker.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AskApiTest {
    @Autowired
    MockMvc mvc;

    @Test
    void aiOff() throws Exception {
        mvc.perform(get("/api/ai/ask").param("q", "Give me one tip"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("AI is switched off: run with the ai profile"));
    }

    @Test
    void missingQuestion() throws Exception {
        mvc.perform(get("/api/ai/ask")).andExpect(status().isBadRequest());
    }

    @Test
    void blankQuestionsAreRejectedBeforeCheckingTheModel() throws Exception {
        for (String question : new String[]{"", "  \t\n"}) {
            mvc.perform(get("/api/ai/ask").param("q", question))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("q can't be empty"));
        }
    }
}
