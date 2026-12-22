package com.techmas.goal_tracker.goal;

import com.techmas.goal_tracker.checkin.CheckInRepository;
import com.techmas.goal_tracker.checkin.CheckInSearch;
import com.techmas.goal_tracker.milestone.MilestoneRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

// The same API as yesterday, now backed by a database.
//   GET    /api/goals        → list them
//   GET    /api/goals/{id}   → one goal (404 if it doesn't exist)
//   POST   /api/goals        → create one (201 + where to find it)
//   DELETE /api/goals/{id}   → delete one, with its check-ins and milestones(204)
@RestController
@RequestMapping("/api/goals")
public class GoalController {

    // The Map and the AtomicLong are gone. The two repositories replace them.
    private final GoalRepository goals;
    private final CheckInRepository checkIns;
    private final MilestoneRepository milestones;
    private final CheckInSearch search;

    // We never write "new GoalRepository()". Spring creates the repositories
    // and passes them in here when it creates this controller.
    public GoalController(GoalRepository goals, CheckInRepository checkIns, MilestoneRepository milestones,
                          CheckInSearch search) {
        this.goals = goals;
        this.checkIns = checkIns;
        this.milestones = milestones;
        this.search = search;
    }

    // GET /api/goals → every goal, oldest first. The database does the sorting now.
    @GetMapping
    public List<Goal> list() {
        return goals.findAllByOrderByIdAsc();
    }

    // GET /api/goals/1 → one goal, or 404.
    // findById gives back a box that either holds the goal or is empty.
    // orElseThrow opens it: hand over the goal, or throw our 404 if it's empty.
    @GetMapping("/{id}")
    public Goal get(@PathVariable Long id) {
        return goals.findById(id).orElseThrow(() -> notFound(id));
    }

    // POST /api/goals → create a goal. Status 201.
    @PostMapping
    public ResponseEntity<Goal> create(@Valid @RequestBody NewGoal request) {
        // save() stores the goal as a new row and hands it back,
        // now with the id the database picked.
        Goal goal = goals.save(new Goal(request.title().strip(), request.why()));
        return ResponseEntity.created(URI.create("/api/goals/" + goal.getId())).body(goal);
    }

    // DELETE /api/goals/1 → delete the goal AND its check-ins. Status 204, or 404.
    // @Transactional: relational rows and enabled pgvector data share the same database transaction.
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id) {
        Goal goal = get(id);            // reuses the method above, 404 included
        checkIns.deleteByGoal(goal);    // first the check-ins that point at the goal
        milestones.deleteByGoal(goal);  // and the milestones that point at it
        search.removeGoal(goal);        // and its indexed notes, in the same database transaction
        goals.delete(goal);             // then the goal itself
    }

    // The 404 for "no such goal", in one place.
    // It's public and static so CheckInController can use it too.
    public static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No goal with id " + id);
    }
}
