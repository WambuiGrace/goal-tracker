package com.techmas.goal_tracker.progress;

import com.techmas.goal_tracker.checkin.CheckIn;
import com.techmas.goal_tracker.checkin.CheckInRepository;
import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.GoalRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.stream.Collectors;

//   GET /api/goals/{goalId}/progress → streaks and how often you've been on track
@RestController
public class ProgressController {

    // The same two repositories as CheckInController, passed in by Spring.
    private final GoalRepository goals;
    private final CheckInRepository checkIns;

    public ProgressController(GoalRepository goals, CheckInRepository checkIns) {
        this.goals = goals;
        this.checkIns = checkIns;
    }

    // There's only one address in this class, so it's written in full here
    // instead of using @RequestMapping on the class.
    @GetMapping("/api/goals/{goalId}/progress")
    public Progress progress(@PathVariable Long goalId) {
        // 1. Make sure the goal exists (404 if not).
        Goal goal = goals.findById(goalId).orElseThrow(() -> GoalController.notFound(goalId));

        // 2. Load its check-ins and reshape them into what the calculator wants:
        //    a Map from each week's Monday → whether that week was on track.
        var weeks = checkIns.findByGoalOrderByWeekOfDesc(goal).stream()
                .collect(Collectors.toMap(CheckIn::getWeekOf, CheckIn::isOnTrack));

        // 3. Hand them to the calculator, along with today's date.
        //    This is the one place the real "today" comes from.
        return StreakCalculator.calculate(weeks, LocalDate.now());
    }
}