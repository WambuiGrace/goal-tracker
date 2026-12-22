package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CheckInSearchApiTest.FakeSearch.class)
@Transactional
class CheckInSearchApiTest {
    static class FakeEmbeddingModel implements EmbeddingModel {
        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            for (String text : request.getInstructions()) {
                embeddings.add(new Embedding(vector(text), embeddings.size()));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return vector(document.getText());
        }

        @Override
        public int dimensions() { return 2; }

        private static float[] vector(String text) {
            String normalized = text.toLowerCase(Locale.ROOT);
            boolean tired = normalized.contains("tired") || normalized.contains("exhausted")
                    || normalized.contains("burnt");
            return tired ? new float[]{1f, 0.1f} : new float[]{0.1f, 1f};
        }
    }

    @TestConfiguration
    static class FakeSearch {
        @Bean
        VectorStore vectorStore() {
            return SimpleVectorStore.builder(new FakeEmbeddingModel()).build();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired GoalRepository goals;
    @Autowired CheckInRepository checkIns;
    @Autowired VectorStore vectorStore;

    @Test
    void closestMeaningFirst() throws Exception {
        Goal goal = goal();
        checkIn(goal, "2026-11-02", "Great week, ran three times");
        checkIn(goal, "2026-11-09", "Exhausted, skipped two runs");
        mvc.perform(get(path(goal) + "/search").param("q", "burnt out"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].checkIn.note").value("Exhausted, skipped two runs"))
                .andExpect(jsonPath("$[0].checkIn.goalId").value(goal.getId()))
                .andExpect(jsonPath("$[0].checkIn.onTrack").value(true))
                .andExpect(jsonPath("$[0].checkIn.createdAt").exists())
                .andExpect(jsonPath("$[0].score").value(1.0));
    }

    @Test
    void onlyRequestedGoal() throws Exception {
        Goal running = goal();
        Goal reading = goal();
        checkIn(running, "2026-11-02", "So tired this week");
        checkIn(reading, "2026-11-02", "Too tired to read");
        mvc.perform(get(path(running) + "/search").param("q", "tired"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].checkIn.note").value("So tired this week"));
    }

    @Test
    void reindexesOldNotesWithoutDuplicatesAndSkipsBlankNotes() throws Exception {
        Goal goal = goal();
        // Direct repository saves simulate notes created before indexing existed.
        checkIns.save(new CheckIn(goal, LocalDate.of(2026, 11, 2), true, "Exhausted"));
        checkIns.save(new CheckIn(goal, LocalDate.of(2026, 11, 9), true, null));
        checkIns.save(new CheckIn(goal, LocalDate.of(2026, 11, 16), true, "  "));
        mvc.perform(get(path(goal) + "/search").param("q", "tired"))
                .andExpect(jsonPath("$.length()").value(0));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path(goal) + "/reindex"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.indexed").value(1));
        }
        mvc.perform(get(path(goal) + "/search").param("q", "tired"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void atMostFiveResults() throws Exception {
        Goal goal = goal();
        for (int i = 0; i < 7; i++) {
            checkIn(goal, LocalDate.of(2026, 9, 7).plusWeeks(i).toString(), "Tired this week");
        }
        mvc.perform(get(path(goal) + "/search").param("q", "tired"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void skipsStaleAndCrossGoalEntriesEvenIfMetadataIsWrong() throws Exception {
        Goal requested = goal();
        Goal other = goal();
        CheckIn foreign = checkIns.save(new CheckIn(other, LocalDate.of(2026, 11, 2), true, "Exhausted"));
        vectorStore.add(List.of(
                new Document("Exhausted", Map.of("goalId", requested.getId().toString(), "checkInId", foreign.getId().toString())),
                new Document("Exhausted", Map.of("goalId", requested.getId().toString(), "checkInId", Long.toString(Long.MAX_VALUE)))));
        mvc.perform(get(path(requested) + "/search").param("q", "tired"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deletionRemovesOnlyThatGoalsVectors() throws Exception {
        Goal deleted = goal();
        Goal kept = goal();
        checkIn(deleted, "2026-11-02", "Exhausted");
        checkIn(kept, "2026-11-02", "Tired");
        mvc.perform(delete("/api/goals/" + deleted.getId())).andExpect(status().isNoContent());
        assertTrue(vectorStore.similaritySearch(SearchRequest.builder().query("tired")
                .filterExpression("goalId == '" + deleted.getId() + "'").build()).isEmpty());
        assertEquals(1, vectorStore.similaritySearch(SearchRequest.builder().query("tired")
                .filterExpression("goalId == '" + kept.getId() + "'").build()).size());
    }

    @Test
    void emptyGoalHasNoMatchesAndZeroReindexCount() throws Exception {
        Goal goal = goal();
        mvc.perform(get(path(goal) + "/search").param("q", "tired"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post(path(goal) + "/reindex"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.indexed").value(0));
    }

    private Goal goal() { return goals.save(new Goal("Run a half marathon", null)); }
    private static String path(Goal goal) { return "/api/goals/" + goal.getId() + "/check-ins"; }

    private void checkIn(Goal goal, String date, String note) throws Exception {
        mvc.perform(post(path(goal)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"onTrack":true,"date":"%s","note":"%s"}
                                """.formatted(date, note)))
                .andExpect(status().isCreated());
    }
}
