package com.techmas.goal_tracker.coach;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.GoalRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

//   GET /api/goals/{goalId}/nudge → this week's nudge from the AI coach
@RestController
public class NudgeController {

    private final GoalRepository goals;
    private final NudgeService coach;

    public NudgeController(GoalRepository goals, NudgeService coach) {
        this.goals = goals;
        this.coach = coach;
    }

    // 200 with a nudge (from the AI, or the fallback), or 404 if there's no such goal.
    @GetMapping("/api/goals/{goalId}/nudge")
    public Nudge nudge(@PathVariable Long goalId) {
        Goal goal = goals.findById(goalId).orElseThrow(() -> GoalController.notFound(goalId));
        return coach.nudge(goal);
    }
}
