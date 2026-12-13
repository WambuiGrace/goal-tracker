package com.techmas.goal_tracker.goal;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// a REST API for goals.
//   GET    /api/goals        → list them
//   GET    /api/goals/{id}   → one goal (404 if it doesn't exist)
//   POST   /api/goals        → create one (201 + where to find it)
//   DELETE /api/goals/{id}   → delete one (204)
// Goals live in memory for now, so they vanish when the app stops. Adding a database fixes that.

// @RestController: this class answers web requests, and what its methods
//                  return is sent back as JSON.
// @RequestMapping: every address in this class starts with /api/goals.
@RestController
@RequestMapping("/api/goals")
public class GoalController {

    // Where the goals are kept: a lookup table from an id to its goal.
    // ConcurrentHashMap is a Map that stays correct when two requests
    // arrive at the same moment.
    private final Map<Long, Goal> goals = new ConcurrentHashMap<>();

    // A counter that hands out the next free id: 1, then 2, then 3...
    // AtomicLong makes sure two requests never get the same number.
    private final AtomicLong nextId = new AtomicLong(1);

    // GET /api/goals → every goal, as a JSON list. Status 200.
    @GetMapping
    public List<Goal> list() {
        // A Map has no order, so sort by id: oldest goal first.
        return goals.values().stream().sorted((a, b) -> a.getId().compareTo(b.getId())).toList();
    }

    // GET /api/goals/1 → one goal. Status 200, or 404 if there's no such goal.
    // @PathVariable reads the 1 out of the address and puts it in "id".
    @GetMapping("/{id}")
    public Goal get(@PathVariable Long id) {
        Goal goal = goals.get(id);   // null if nothing is stored under that id
        if (goal == null) {
            // Throwing this makes Spring answer with a 404 and our message.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No goal with id " + id);
        }
        return goal;
    }

    // POST /api/goals → create a goal from the JSON that was sent. Status 201.
    // @RequestBody turns that JSON into a NewGoal.
    // @Valid checks NewGoal's rules first. If one is broken, this method
    // never runs and the sender gets a 400.
    @PostMapping
    public ResponseEntity<Goal> create(@Valid @RequestBody NewGoal request) {
        // Build the real Goal: a fresh id, plus what the sender gave us.
        // strip() removes any spaces from the start and end of the title.
        Goal goal = new Goal(nextId.getAndIncrement(), request.title().strip(), request.why());

        // Store it under its id so we can find it again.
        goals.put(goal.getId(), goal);

        // Answer 201 Created, with the new goal's address (/api/goals/1)
        // and the goal itself as JSON.
        return ResponseEntity.created(URI.create("/api/goals/" + goal.getId())).body(goal);
    }

    // DELETE /api/goals/1 → delete one goal. Status 204, or 404 if there's no such goal.
    // @ResponseStatus sets the code for when it works: 204, "done, nothing to send back".
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        // remove() hands back the goal it removed, or null if there wasn't one.
        if (goals.remove(id) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No goal with id " + id);
        }
    }
}