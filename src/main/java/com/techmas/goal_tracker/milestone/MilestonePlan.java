package com.techmas.goal_tracker.milestone;

import java.util.List;

// The shape of the answer we want from the model:
//   { "milestones": [ { "month": 1, "title": "..." }, ... ] }
//
// MilestonePlan is the whole answer: the list of 12 milestones.
// PlannedMilestone is one of them: a month and what to do.
// (It's not called Milestone because that name is taken by the table.)
public record MilestonePlan(List<PlannedMilestone> milestones) {

    public record PlannedMilestone(int month, String title) {}
}