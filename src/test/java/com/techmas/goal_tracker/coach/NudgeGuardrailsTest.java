package com.techmas.goal_tracker.coach;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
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

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Every guardrail, tested with a fake model that misbehaves on purpose.
// coach.timeout=500ms: the "slow" test only has to wait half a second.
@SpringBootTest(properties = "coach.timeout=500ms")
@AutoConfigureMockMvc
@Transactional
class NudgeGuardrailsTest {

    // The fake model. Each test decides how it behaves: what it answers, or what goes wrong,
    // and why it stopped. Gemini says "STOP" when it finished on its own.
    static class FakeChatModel implements ChatModel {
        Supplier<String> behaviour;
        String finishReason;
        int calls;          // how many times the model was asked

        @Override
        public ChatResponse call(Prompt prompt) {
            calls++;
            return new ChatResponse(List.of(new Generation(new AssistantMessage(behaviour.get()),
                    ChatGenerationMetadata.builder().finishReason(finishReason).build())));
        }
    }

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

    String goal;

    // Before each test: a goal with a 2-week streak (last week and the week before).
    @BeforeEach
    void twoWeekStreak() throws Exception {
        fakeModel.calls = 0;
        fakeModel.finishReason = "STOP";
        goal = mvc.perform(post("/api/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Run a half marathon" }
                                """))
                .andReturn().getResponse().getHeader("Location");
        checkIn(1);
        checkIn(2);
    }

    @Test
    @DisplayName("a good answer, with numbers from the facts → used, source ai")
    void goodAnswer() throws Exception {
        fakeModel.behaviour = () -> "Nice 2-week streak, on track 100% of the time! Check in this week to keep it going.";
        mvc.perform(get(goal + "/nudge"))
                .andExpect(jsonPath("$.source").value("ai"))
                .andExpect(jsonPath("$.nudge").value("Nice 2-week streak, on track 100% of the time! Check in this week to keep it going."));
    }

    @Test
    @DisplayName("an empty answer → fallback")
    void emptyAnswer() throws Exception {
        fakeModel.behaviour = () -> "   ";
        expectFallback();
    }

    @Test
    @DisplayName("3 paragraphs → fallback")
    void tooLong() throws Exception {
        fakeModel.behaviour = () -> "Great job this week! ".repeat(10) + "\n\n"
                + "Keep running. ".repeat(10) + "\n\n" + "You can do it. ".repeat(10);
        expectFallback();
    }

    @Test
    @DisplayName("cut off by the token limit → fallback")
    void cutOff() throws Exception {
        fakeModel.behaviour = () -> "You're building a strong foundation with";
        fakeModel.finishReason = "MAX_TOKENS";
        expectFallback();
    }

    @Test
    @DisplayName("blocked by the safety filter → fallback")
    void filtered() throws Exception {
        fakeModel.behaviour = () -> "Keep going!";
        fakeModel.finishReason = "SAFETY";
        expectFallback();
    }

    @Test
    @DisplayName("a made-up streak → fallback")
    void wrongStreak() throws Exception {
        fakeModel.behaviour = () -> "Amazing 10-week streak! Keep it up.";
        expectFallback();
    }

    @Test
    @DisplayName("any other made-up number → fallback")
    void madeUpNumber() throws Exception {
        fakeModel.behaviour = () -> "You've been on track 80% of the time. Keep it up!";
        expectFallback();
    }

    @Test
    @DisplayName("the model throws an error → fallback")
    void modelFails() throws Exception {
        fakeModel.behaviour = () -> { throw new RuntimeException("Gemini is down"); };
        expectFallback();
    }

    @Test
    @DisplayName("the model is too slow → fallback, without waiting for it")
    void tooSlow() throws Exception {
        fakeModel.behaviour = () -> {
            try { Thread.sleep(5_000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return "Sorry I'm late!";
        };
        long start = System.currentTimeMillis();
        expectFallback();
        assertThat(System.currentTimeMillis() - start).isLessThan(2_000);    // gave up after 0.5 s
    }

    @Test
    @DisplayName("two calls on the same day → the model is asked once; a new check-in → asked again")
    void onceADay() throws Exception {
        fakeModel.behaviour = () -> "Keep going!";

        mvc.perform(get(goal + "/nudge")).andExpect(jsonPath("$.source").value("ai"));
        mvc.perform(get(goal + "/nudge")).andExpect(jsonPath("$.source").value("ai"));
        assertThat(fakeModel.calls).isEqualTo(1);

        checkIn(0);                                                // this week: the facts changed
        mvc.perform(get(goal + "/nudge")).andExpect(jsonPath("$.basedOn.currentStreak").value(3));
        assertThat(fakeModel.calls).isEqualTo(2);
    }

    // The fallback for a 2-week streak, with no check-in yet this week.
    private void expectFallback() throws Exception {
        mvc.perform(get(goal + "/nudge"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("fallback"))
                .andExpect(jsonPath("$.nudge").value("You're on a 2-week streak. Check in this week to make it 3."));
    }

    // Checks in (on track) for the week that was this many weeks ago. 0 = this week.
    private void checkIn(int weeksAgo) throws Exception {
        mvc.perform(post(goal + "/check-ins")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "onTrack": true, "date": "%s" }
                                """.formatted(LocalDate.now().minusWeeks(weeksAgo))))
                .andExpect(status().isCreated());
    }
}
