package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// No test transaction: verify that failed indexing does not undo a committed check-in,
// and failed vector deletion rolls back the actual controller transaction.
@SpringBootTest
@AutoConfigureMockMvc
class CheckInSearchFailureTest {
    @Autowired MockMvc mvc;
    @Autowired GoalRepository goals;
    @Autowired CheckInRepository checkIns;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean VectorStore vectorStore;
    Goal goal;

    @BeforeEach
    void createGoal() { goal = goals.save(new Goal("Running", null)); }

    @AfterEach
    void cleanup() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            checkIns.deleteByGoal(goal);
            goals.delete(goal);
        });
    }

    @Test
    void embeddingFailureDoesNotLoseSavedCheckIn() throws Exception {
        doThrow(new IllegalStateException("private provider error")).when(vectorStore).add(anyList());
        mvc.perform(post(path()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"onTrack\":false,\"note\":\"Exhausted\",\"date\":\"2026-11-02\"}"))
                .andExpect(status().isCreated());
        assertEquals("Exhausted", checkIns.findByGoalOrderByWeekOfDesc(goal).getFirst().getNote());
        verify(vectorStore).add(anyList());
    }

    @Test
    void blankNotesDoNotCallEmbeddingProvider() throws Exception {
        mvc.perform(post(path()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"onTrack\":true,\"note\":\"  \"}"))
                .andExpect(status().isCreated());
        verifyNoInteractions(vectorStore);
    }

    @Test
    void searchFailureHasSafeError() throws Exception {
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new IllegalStateException("private provider error"));
        mvc.perform(get(path() + "/search").param("q", "tired"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("Could not search check-ins; try again later"));
    }

    @Test
    void reindexFailureDoesNotReportSuccessOrDeleteNotes() throws Exception {
        checkIns.save(new CheckIn(goal, LocalDate.of(2026, 11, 2), true, "Exhausted"));
        doThrow(new IllegalStateException("private provider error")).when(vectorStore).add(anyList());
        mvc.perform(post(path() + "/reindex"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("Could not reindex check-ins; retry the reindex request"));
        assertEquals(1, checkIns.findByGoalOrderByWeekOfDesc(goal).size());
    }

    @Test
    void vectorDeletionFailureRollsBackGoalAndCheckInDeletion() throws Exception {
        CheckIn checkIn = checkIns.save(new CheckIn(goal, LocalDate.of(2026, 11, 2), true, "Exhausted"));
        doThrow(new IllegalStateException("database unavailable"))
                .when(vectorStore).delete(any(Filter.Expression.class));
        mvc.perform(delete("/api/goals/" + goal.getId()))
                .andExpect(status().isBadGateway());
        assertTrue(goals.existsById(goal.getId()));
        assertTrue(checkIns.existsById(checkIn.getId()));
    }

    private String path() { return "/api/goals/" + goal.getId() + "/check-ins"; }
}
