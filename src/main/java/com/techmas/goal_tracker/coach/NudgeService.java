package com.techmas.goal_tracker.coach;

import com.techmas.goal_tracker.checkin.CheckIn;
import com.techmas.goal_tracker.checkin.CheckInRepository;
import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.milestone.Milestone;
import com.techmas.goal_tracker.milestone.MilestoneRepository;
import com.techmas.goal_tracker.progress.Progress;
import com.techmas.goal_tracker.progress.StreakCalculator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.stream.Collectors;

// The AI coach: gathers the facts about a goal, asks the model for a nudge,
// and checks the answer. If anything goes wrong, it falls back to a plain nudge.
@Service
public class NudgeService {

    private static final Logger log = LoggerFactory.getLogger(NudgeService.class);

    // A nudge is a few sentences: about 50–100 tokens. 200 is plenty, and caps what one answer can cost.
    private static final int MAX_TOKENS = 200;

    private final ObjectProvider<ChatModel> chatModel;
    private final CheckInRepository checkIns;
    private final MilestoneRepository milestones;

    // How long we wait for the model before giving up. 10 seconds unless you set coach.timeout.
    private final Duration timeout;

    // Runs the model call on its own thread, so we can stop waiting for it.
    private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

    // Today's AI nudge for each goal, by goal id.
    private final Map<Long, Saved> saved = new ConcurrentHashMap<>();

    private record Saved(LocalDate day, Nudge nudge) {}

    // What came back from the model: its words, and why it stopped (Gemini: "STOP", "MAX_TOKENS", ...).
    private record Reply(String text, String finishReason) {}

    public NudgeService(ObjectProvider<ChatModel> chatModel, CheckInRepository checkIns,
                        MilestoneRepository milestones, @Value("${coach.timeout:10s}") Duration timeout) {
        this.chatModel = chatModel;
        this.checkIns = checkIns;
        this.milestones = milestones;
        this.timeout = timeout;
    }

    public Nudge nudge(Goal goal) {
        // 1. The facts. The model has no memory, so we send everything, every time.
        LocalDate today = LocalDate.now();
        List<CheckIn> all = checkIns.findByGoalOrderByWeekOfDesc(goal);
        Progress progress = StreakCalculator.calculate(
                all.stream().collect(Collectors.toMap(CheckIn::getWeekOf, CheckIn::isOnTrack)), today);
        List<CheckIn> recent = all.stream().limit(NudgePrompt.MAX_NOTES).toList();
        // The milestones are for 2027. Until 2027 starts, use January's.
        int month = today.getYear() < 2027 ? 1 : today.getMonthValue();
        Optional<Milestone> milestone = milestones.findByGoalAndMonth(goal, month);

        var basedOn = new Nudge.BasedOn(
                progress.currentStreak(),
                progress.checkedInThisWeek(),
                progress.onTrackPercent(),
                recent.size(),
                milestone.map(Milestone::getTitle).orElse(null));

        // 2. COST: already asked today, about these exact facts? Send that nudge again.
        //    A new check-in changes the facts, so it gets a fresh nudge.
        Saved previous = saved.get(goal.getId());
        if (previous != null && previous.day().equals(today) && previous.nudge().basedOn().equals(basedOn)) {
            return previous.nudge();
        }

        // 3. Ask the model (empty if AI is off, too slow, or failed).
        String facts = NudgePrompt.facts(goal, progress, recent, milestone, today);
        long start = System.nanoTime();
        Optional<Reply> reply = ask(facts, goal.getId());
        long ms = (System.nanoTime() - start) / 1_000_000;

        // 4. OUTPUT: check the answer in code. Only an answer that passes is used, and saved.
        if (reply.isPresent()) {
            String answer = reply.get().text();
            Optional<String> problem = NudgeCheck.problem(answer, reply.get().finishReason(), facts);
            if (problem.isEmpty()) {
                var nudge = new Nudge(answer.strip(), "ai", basedOn);
                saved.put(goal.getId(), new Saved(today, nudge));
                log.info("Nudge for goal {} from the AI in {} ms", goal.getId(), ms);
                return nudge;
            }
            log.warn("Nudge for goal {} failed our checks ({})", goal.getId(), problem.get());
            log.debug("The answer for goal {}: {}", goal.getId(), answer);
        }

        // 5. FAILURE: anything went wrong → the plain nudge. The user always gets something.
        log.info("Nudge for goal {}: sent the fallback after {} ms", goal.getId(), ms);
        return new Nudge(FallbackNudge.write(progress, milestone), "fallback", basedOn);
    }

    // Ask the model, but never wait longer than the timeout, and never let an error escape.
    // An empty Optional means "no answer": the caller falls back.
    private Optional<Reply> ask(String facts, Long goalId) {
        ChatModel model = chatModel.getIfAvailable();
        if (model == null) {
            return Optional.empty();                   // AI is switched off: nothing to log
        }
        // .chatResponse() instead of .content(): we need the finish reason as well as the words.
        Future<ChatResponse> call = calls.submit(() -> ChatClient.create(model).prompt()
                .system(NudgePrompt.RULES)
                .user(facts)
                .options(ChatOptions.builder().maxTokens(MAX_TOKENS))
                .call()
                .chatResponse());
        try {
            ChatResponse response = call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (response == null || response.getResult() == null) {
                return Optional.empty();
            }
            Generation result = response.getResult();
            return Optional.of(new Reply(result.getOutput().getText(), result.getMetadata().getFinishReason()));
        } catch (TimeoutException e) {
            call.cancel(true);                         // stop waiting
            log.warn("Nudge for goal {}: no answer after {} ms", goalId, timeout.toMillis());
        } catch (ExecutionException e) {
            log.warn("Nudge for goal {}: the AI call failed: {}", goalId, e.getCause().toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return Optional.empty();
    }
}
