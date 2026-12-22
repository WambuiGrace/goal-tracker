package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import com.techmas.goal_tracker.goal.GoalController;
import com.techmas.goal_tracker.goal.GoalRepository;
import com.techmas.goal_tracker.progress.StreakCalculator;

import jakarta.validation.Valid;
import org.springframework.ai.document.Document;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// The API for check-ins.
//   GET  /api/goals/{goalId}/check-ins/search?q=... searches notes by meaning
//   POST /api/goals/{goalId}/check-ins/reindex embeds existing notes
//   GET  /api/goals/{goalId}/check-ins  → this goal's check-ins, newest first
//   POST /api/goals/{goalId}/check-ins  → check in for this week (409 if you already did)

// {goalId} in the address is a blank that gets filled in by each request:
// /api/goals/1/check-ins, /api/goals/2/check-ins, and so on.
@RestController
@RequestMapping("/api/goals/{goalId}/check-ins")
public class CheckInController {

    // Repositories save/load check-ins; search maintains their optional vector index.
    private final GoalRepository goals;
    private final CheckInRepository checkIns;
    private final CheckInSearch search;

    public CheckInController(GoalRepository goals, CheckInRepository checkIns, CheckInSearch search) {
        this.goals = goals;
        this.checkIns = checkIns;
        this.search = search;
    }

    public record Match(double score, CheckIn checkIn) {}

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

        // Save first, then index. A provider outage must not lose the check-in.
        CheckIn saved = checkIns.save(new CheckIn(goal, weekOf, request.onTrack(), request.note()));
        search.add(saved);
        return saved;
    }

    // GET .../search?q=... returns up to five matches, closest first.
    @GetMapping("/search")
    public List<Match> search(@PathVariable Long goalId, @RequestParam("q") String q) {
        if (q.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q can't be empty");
        }
        List<Document> documents = search.search(findGoal(goalId), q);
        List<Long> ids = documents.stream().map(CheckInSearch::checkInId).toList();
        Map<Long, CheckIn> byId = checkIns.findAllById(ids).stream()
                .filter(c -> goalId.equals(c.getGoalId()))
                .collect(Collectors.toMap(CheckIn::getId, Function.identity()));
        // The relational table is authoritative; skip stale entries and keep ranking order.
        return documents.stream()
                .filter(d -> byId.containsKey(CheckInSearch.checkInId(d)))
                .map(d -> new Match(Math.round(d.getScore() * 100) / 100.0,
                        byId.get(CheckInSearch.checkInId(d))))
                .toList();
    }

    // POST .../reindex embeds old notes; deterministic document IDs make retries safe.
    @PostMapping("/reindex")
    public Map<String, Integer> reindex(@PathVariable Long goalId) {
        Goal goal = findGoal(goalId);
        return Map.of("indexed", search.addAll(checkIns.findByGoalOrderByWeekOfDesc(goal)));
    }

    // Used by every method: load the goal, or answer 404 with the same
    // message GoalController uses.
    private Goal findGoal(Long goalId) {
        return goals.findById(goalId).orElseThrow(() -> GoalController.notFound(goalId));
    }
}
