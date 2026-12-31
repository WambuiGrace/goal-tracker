package com.techmas.goal_tracker.web;

import com.techmas.goal_tracker.checkin.CheckInController;
import com.techmas.goal_tracker.checkin.NewCheckIn;
import com.techmas.goal_tracker.coach.NudgeController;
import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.NewGoal;
import com.techmas.goal_tracker.milestone.MilestoneController;
import com.techmas.goal_tracker.progress.Progress;
import com.techmas.goal_tracker.progress.ProgressController;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

// The web pages.
//   GET  /                       → your goals, and a form to add one
//   POST /goals                  → add a goal
//   GET  /goals/{id}             → one goal: streak, nudge, check-in form, milestones, check-ins
//   POST /goals/{id}/check-ins   → check in for this week
//   POST /goals/{id}/milestones  → plan the year with AI

// @Controller, not @RestController: each method returns the NAME of a template,
// like "goals", and Thymeleaf turns src/main/resources/templates/goals.html into the page.
@Controller
public class PageController {

    // The pages use the API's controllers as plain Java objects, not over HTTP.
    // Same rules, same checks, same 404s: the logic lives in one place.
    private final GoalController goals;
    private final ProgressController progress;
    private final NudgeController nudges;
    private final MilestoneController milestones;
    private final CheckInController checkIns;

    public PageController(GoalController goals, ProgressController progress, NudgeController nudges,
                          MilestoneController milestones, CheckInController checkIns) {
        this.goals = goals;
        this.progress = progress;
        this.nudges = nudges;
        this.milestones = milestones;
        this.checkIns = checkIns;
    }

    // One line on the home page: a goal and how it's going.
    record GoalRow(Goal goal, Progress progress) {}

    // "Jan", "Feb", ... "Dec", for the milestones list.
    private static final List<String> MONTHS = Arrays.stream(Month.values())
            .map(m -> m.getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
            .toList();

    // GET / → the home page.
    // The Model is a Map of everything the template can use, by name.
    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("rows", rows());
        model.addAttribute("newGoal", new NewGoal("", ""));    // the empty form
        return "goals";
    }

    // POST /goals → add a goal from the form.
    // @Valid checks it with NewGoal's rules, like the API does.
    // BindingResult holds what went wrong, instead of answering 400.
    @PostMapping("/goals")
    public String addGoal(@Valid @ModelAttribute("newGoal") NewGoal newGoal, BindingResult result, Model model) {
        if (result.hasErrors()) {
            // Show the same page again, with the errors and what they typed.
            model.addAttribute("rows", rows());
            return "goals";
        }
        goals.create(newGoal);
        // Post/Redirect/Get: send the browser to GET /, so a refresh can't add the goal twice.
        return "redirect:/";
    }

    // GET /goals/1 → one goal's page. 404 if there's no such goal.
    @GetMapping("/goals/{id}")
    public String goal(@PathVariable Long id, Model model) {
        model.addAttribute("goal", goals.get(id));
        model.addAttribute("progress", progress.progress(id));
        model.addAttribute("nudge", nudges.nudge(id));
        model.addAttribute("milestones", milestones.list(id));
        model.addAttribute("months", MONTHS);
        model.addAttribute("checkIns", checkIns.list(id));
        return "goal";
    }

    // POST /goals/1/check-ins → check in from the form, then back to the goal's page.
    @PostMapping("/goals/{id}/check-ins")
    public String checkIn(@PathVariable Long id, @Valid NewCheckIn form, BindingResult result,
                          RedirectAttributes flash) {
        if (result.hasErrors()) {
            flash.addFlashAttribute("error", result.getFieldErrors().getFirst().getDefaultMessage());
            return "redirect:/goals/" + id;
        }
        // An empty note box sends "", which we store as no note at all.
        String note = form.note() == null || form.note().isBlank() ? null : form.note().strip();
        try {
            checkIns.create(id, new NewCheckIn(form.onTrack(), note, form.date()));
            flash.addFlashAttribute("message", "Checked in. See you next week!");
        } catch (ResponseStatusException e) {
            flash.addFlashAttribute("error", e.getReason());       // e.g. already checked in this week
        }
        return "redirect:/goals/" + id;
    }

    // POST /goals/1/milestones → plan the year, then back to the goal's page.
    @PostMapping("/goals/{id}/milestones")
    public String planYear(@PathVariable Long id, RedirectAttributes flash) {
        try {
            milestones.create(id);
        } catch (ResponseStatusException e) {
            flash.addFlashAttribute("error", e.getReason());       // e.g. AI is switched off
        }
        return "redirect:/goals/" + id;
    }

    // Every goal, with its progress.
    private List<GoalRow> rows() {
        return goals.list().stream()
                .map(g -> new GoalRow(g, progress.progress(g.getId())))
                .toList();
    }
}