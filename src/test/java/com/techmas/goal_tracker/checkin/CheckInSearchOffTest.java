package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CheckInSearchOffTest {
    @Autowired MockMvc mvc;
    @Autowired GoalRepository goals;

    @Test
    void checkInsStillSaveAndGoalsStillDeleteWithSearchOff() throws Exception {
        Goal goal = goals.save(new Goal("Running", null));
        String path = "/api/goals/" + goal.getId() + "/check-ins";
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"onTrack\":false,\"note\":\"Exhausted\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get(path + "/search").param("q", "tired"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Search is switched off: run with the supabase and ai profiles"));
        mvc.perform(delete("/api/goals/" + goal.getId())).andExpect(status().isNoContent());
    }

    @Test
    void reindexIsUnavailableEvenWhenTheGoalHasNoNotes() throws Exception {
        Goal goal = goals.save(new Goal("Running", null));
        mvc.perform(post("/api/goals/" + goal.getId() + "/check-ins/reindex"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void queryValidationAndMissingGoalsTakePrecedenceOverSearchAvailability() throws Exception {
        String path = "/api/goals/9223372036854775807/check-ins";
        mvc.perform(get(path + "/search")).andExpect(status().isBadRequest());
        for (String query : new String[]{"", "  "}) {
            mvc.perform(get(path + "/search").param("q", query))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("q can't be empty"));
        }
        mvc.perform(get(path + "/search").param("q", "tired")).andExpect(status().isNotFound());
        mvc.perform(post(path + "/reindex")).andExpect(status().isNotFound());
    }
}
