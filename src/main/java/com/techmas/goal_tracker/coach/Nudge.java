package com.techmas.goal_tracker.coach;

// What GET /nudge sends back: the model's words, and the facts it was given.
//   { "nudge": "...", "basedOn": { "currentStreak": 3, ... } }
public record Nudge(String nudge, BasedOn basedOn) {

    // Exactly the numbers the model was given, so its words can be checked against them.
    // milestone is null when this month has none.
    public record BasedOn(
            int currentStreak,
            boolean checkedInThisWeek,
            int onTrackPercent,
            int checkInsSent,
            String milestone
    ) {}
}
