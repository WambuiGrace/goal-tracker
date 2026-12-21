package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.GoalRepository;
import com.techmas.goal_tracker.progress.StreakCalculator;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

// The API for check-ins.
//   GET  /api/goals/{goalId}/check-ins  → this goal's check-ins, newest first
//   POST /api/goals/{goalId}/check-ins  → check in for this week (409 if you already did)

// {goalId} in the address is a blank that gets filled in by each request:
// /api/goals/1/check-ins, /api/goals/2/check-ins, and so on.
@RestController
@RequestMapping("/api/goals/{goalId}/check-ins")
public class CheckInController {

    // It needs both repositories: goals to check the goal exists,
    // check-ins to save and load. Spring passes them in, like in GoalController.
    private final GoalRepository goals;
    private final CheckInRepository checkIns;

    public CheckInController(GoalRepository goals, CheckInRepository checkIns) {
        this.goals = goals;
        this.checkIns = checkIns;
    }

    // GET → one goal's check-ins, newest week first. 404 if there's no such goal.
    @GetMapping
    public List<CheckIn> list(@PathVariable Long goalId) {
        return checkIns.findByGoalOrderByWeekOfDesc(findGoal(goalId));
    }

    // POST → check in. Status 201, or 400 / 404 / 409 if something is wrong.
    // @ResponseStatus sets the code for when it works: 201 Created.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CheckIn create(@PathVariable Long goalId, @Valid @RequestBody NewCheckIn request) {
        // 1. Make sure the goal exists (404 if not).
        Goal goal = findGoal(goalId);

        // 2. Which day is this check-in for? The date they sent, or today if they sent none.
        LocalDate day = request.date() != null ? request.date() : LocalDate.now();

        // 3. Turn that day into its week's Monday. A Wednesday becomes the
        //    Monday before it; a Monday stays as it is.
        //    TemporalAdjusters comes with Java: ready-made ways to move a date
        //    to a nearby one. previousOrSame(MONDAY) is "the most recent Monday,
        //    or this day if it already is one". with(...) applies it and hands
        //    back a new date, so we don't do the calendar math ourselves.
        LocalDate weekOf = StreakCalculator.mondayOf(day);

        // 4. Already checked in for that week? Answer 409 Conflict.
        if (checkIns.existsByGoalAndWeekOf(goal, weekOf)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already checked in for the week of " + weekOf);
        }

        // 5. Save it, and send back the stored check-in.
        return checkIns.save(new CheckIn(goal, weekOf, request.onTrack(), request.note()));
    }

    // Used by both methods: load the goal, or answer 404 with the same
    // message GoalController uses.
    private Goal findGoal(Long goalId) {
        return goals.findById(goalId).orElseThrow(() -> GoalController.notFound(goalId));
    }
}
