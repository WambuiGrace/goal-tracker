package com.techmas.goal_tracker.coach;

import com.techmas.goal_tracker.checkin.CheckIn;
import com.techmas.goal_tracker.checkin.CheckInRepository;
import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.milestone.Milestone;
import com.techmas.goal_tracker.milestone.MilestoneRepository;
import com.techmas.goal_tracker.progress.Progress;
import com.techmas.goal_tracker.progress.StreakCalculator;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

// The AI coach: gathers the facts about a goal, and asks the model for a nudge.
@Service
public class NudgeService {

    // Same as MilestonePlanner: "a ChatModel, if there is one".
    private final ObjectProvider<ChatModel> chatModel;
    private final CheckInRepository checkIns;
    private final MilestoneRepository milestones;

    public NudgeService(ObjectProvider<ChatModel> chatModel, CheckInRepository checkIns,
                        MilestoneRepository milestones) {
        this.chatModel = chatModel;
        this.checkIns = checkIns;
        this.milestones = milestones;
    }

    public Nudge nudge(Goal goal) {
        // 1. No model → AI is switched off: 503.
        ChatModel model = chatModel.getIfAvailable();
        if (model == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI is switched off: run with the ai profile");
        }

        // 2. The facts. The model has no memory, so we send everything, every time.
        LocalDate today = LocalDate.now();
        List<CheckIn> all = checkIns.findByGoalOrderByWeekOfDesc(goal);
        Progress progress = StreakCalculator.calculate(
                all.stream().collect(Collectors.toMap(CheckIn::getWeekOf, CheckIn::isOnTrack)), today);
        List<CheckIn> recent = all.stream().limit(NudgePrompt.MAX_NOTES).toList();
        // The milestones are for 2027. Until 2027 starts, use January's.
        int month = today.getYear() < 2027 ? 1 : today.getMonthValue();
        Optional<Milestone> milestone = milestones.findByGoalAndMonth(goal, month);

        // 3. Ask: the rules as the system message, the facts as the user message.
        String answer = ChatClient.create(model).prompt()
                .system(NudgePrompt.RULES)
                .user(NudgePrompt.facts(goal, progress, recent, milestone, today))
                .call()
                .content();

        // 4. The nudge, plus exactly which numbers the model was given.
        return new Nudge(answer.strip(), new Nudge.BasedOn(
                progress.currentStreak(),
                progress.checkedInThisWeek(),
                progress.onTrackPercent(),
                recent.size(),
                milestone.map(Milestone::getTitle).orElse(null)));
    }
}
