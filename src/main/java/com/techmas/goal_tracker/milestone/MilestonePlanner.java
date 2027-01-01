package com.techmas.goal_tracker.milestone;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.milestone.MilestonePlan.PlannedMilestone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Asks the model to break a goal into 12 monthly milestones, and checks the answer.
// @Service: a class Spring creates once and passes to whoever needs it,
// like it does with the repositories.
@Service
public class MilestonePlanner {

    // A logger writes lines to the app's output. We use it to record answers we couldn't use.
    private static final Logger log = LoggerFactory.getLogger(MilestonePlanner.class);

    // The rules for the model. They're the same for every goal, so they're the system message.
    private static final String RULES = """
            You are a goal-setting coach.
            Break the goal into exactly 12 milestones, one for each month of 2027, January (1) to December (12).
            Each milestone is one short, concrete thing that can be finished in that month.
            Each title is one line, under 100 characters.
            """;

    // Same as AskController: "a ChatModel, if there is one".
    private final ObjectProvider<ChatModel> chatModel;

    public MilestonePlanner(ObjectProvider<ChatModel> chatModel) {
        this.chatModel = chatModel;
    }

    public List<PlannedMilestone> plan(Goal goal) {
        // 1. No model → AI is switched off: 503.
        ChatModel model = chatModel.getIfAvailable();
        if (model == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI is switched off: run with the ai profile");
        }

        // 2. Ask. The user message has two blanks, {goal} and {why},
        //    filled in from this goal by the two param(...) lines.
        //    A goal's "why" is optional, so we send "not given" when it's empty.
        //    Low temperature: steadier, more predictable plans.
        //    entity(...) asks for JSON shaped like MilestonePlan and turns it into one.
        long start = System.nanoTime();
        MilestonePlan plan;
        try {
            plan = ChatClient.create(model).prompt()
                    .system(RULES)
                    .user(u -> u.text("Goal: {goal}\nWhy it matters: {why}")
                            .param("goal", goal.getTitle())
                            .param("why", goal.getWhy() != null ? goal.getWhy() : "not given"))
                    .options(ChatOptions.builder().temperature(0.2))
                    .call()
                    .entity(MilestonePlan.class);
        } catch (JacksonException e) {
            // JacksonException: the answer couldn't be read as JSON in our shape.
            // (Other errors, like a bad key, are NOT caught here, so you see the real problem.)
            log.warn("Milestone answer for goal {} wasn't valid JSON", goal.getId());
            log.debug("The answer for goal {}: {}", goal.getId(), e.getMessage());
            throw unusable();
        }

        // 3. Never trust the answer blindly: check it before anything gets saved.
        if (!isUsable(plan)) {
            log.warn("Milestone answer for goal {} failed our checks", goal.getId());
            log.debug("The answer for goal {}: {}", goal.getId(), plan);
            throw unusable();
        }
        log.info("Planned 12 milestones for goal {} in {} ms", goal.getId(), (System.nanoTime() - start) / 1_000_000);
        return plan.milestones();
    }

    // Exactly 12 milestones, months 1 to 12 with no repeats, and every title
    // filled in and short enough for the table (200 characters).
    static boolean isUsable(MilestonePlan plan) {
        if (plan == null || plan.milestones() == null || plan.milestones().size() != 12) {
            return false;
        }
        Set<Integer> months = new HashSet<>();
        for (PlannedMilestone m : plan.milestones()) {
            boolean okMonth = m.month() >= 1 && m.month() <= 12 && months.add(m.month());
            boolean okTitle = m.title() != null && !m.title().isBlank() && m.title().strip().length() <= 200;
            if (!okMonth || !okTitle) {
                return false;
            }
        }
        return true;
    }

    // 502 Bad Gateway: "the service we depend on gave us a bad answer".
    private static ResponseStatusException unusable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "The AI gave an answer we couldn't use. Try again.");
    }
}