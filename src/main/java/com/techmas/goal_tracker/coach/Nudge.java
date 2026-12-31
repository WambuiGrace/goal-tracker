package com.techmas.goal_tracker.coach;

// What GET /nudge sends back: the words, where they came from, and the facts behind them.
//   { "nudge": "...", "source": "ai", "basedOn": { "currentStreak": 3, ... } }
// source is "ai" when the model wrote it, "fallback" when our rules did.
public record Nudge(String nudge, String source, BasedOn basedOn) {

    // Exactly the numbers the model was given, so its words can be checked against them.
    // milestone is null when there is none for that month.
    public record BasedOn(
            int currentStreak,
            boolean checkedInThisWeek,
            int onTrackPercent,
            int checkInsSent,
            String milestone
    ) {}
}
