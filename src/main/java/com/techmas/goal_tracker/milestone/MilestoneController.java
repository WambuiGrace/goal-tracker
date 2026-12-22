package com.techmas.goal_tracker.milestone;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.GoalRepository;
import com.techmas.goal_tracker.milestone.MilestonePlan.PlannedMilestone;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// The API for milestones.
//   GET  /api/goals/{goalId}/milestones  → this goal's milestones, January first
//   POST /api/goals/{goalId}/milestones  → ask the AI for 12 milestones and save them
@RestController
@RequestMapping("/api/goals/{goalId}/milestones")
public class MilestoneController {

    private final GoalRepository goals;
    private final MilestoneRepository milestones;
    private final MilestonePlanner planner;

    // Spring passes in the two repositories and the planner.
    public MilestoneController(GoalRepository goals, MilestoneRepository milestones, MilestonePlanner planner) {
        this.goals = goals;
        this.milestones = milestones;
        this.planner = planner;
    }

    // GET → one goal's milestones, January first. 404 if there's no such goal.
    @GetMapping
    public List<Milestone> list(@PathVariable Long goalId) {
        return milestones.findByGoalOrderByMonthAsc(findGoal(goalId));
    }

    // POST → plan and save. 201, or 404 / 409 / 503 / 502 if something is wrong.
    // @Transactional: the 12 saves count as one action. All 12 are saved, or none.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public List<Milestone> create(@PathVariable Long goalId) {
        // 1. Make sure the goal exists (404 if not).
        Goal goal = findGoal(goalId);

        // 2. Already planned? 409 Conflict. We check this BEFORE asking the AI,
        //    so we don't pay for an answer we'd throw away.
        if (milestones.existsByGoal(goal)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This goal already has milestones");
        }

        // 3. Ask the planner (503 if AI is off, 502 if the answer is no good).
        List<PlannedMilestone> plan = planner.plan(goal);

        // 4. Turn each planned milestone into a row, and save all 12.
        List<Milestone> rows = plan.stream()
                .map(p -> new Milestone(goal, p.month(), p.title().strip()))
                .toList();
        milestones.saveAll(rows);

        // 5. Send them back in month order, the same as GET.
        return milestones.findByGoalOrderByMonthAsc(goal);
    }

    // Load the goal, or answer 404 with the same message GoalController uses.
    private Goal findGoal(Long goalId) {
        return goals.findById(goalId).orElseThrow(() -> GoalController.notFound(goalId));
    }
}