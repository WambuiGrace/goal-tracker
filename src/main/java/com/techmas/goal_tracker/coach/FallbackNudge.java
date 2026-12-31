package com.techmas.goal_tracker.coach;

import com.techmas.goal_tracker.milestone.Milestone;
import com.techmas.goal_tracker.progress.Progress;

import java.util.Optional;

// The nudge we give when the AI can't: plain rules, built from the real numbers.
// Never as warm as the AI's nudge, but always right, and always there.
public final class FallbackNudge {

    private FallbackNudge() {}

    public static String write(Progress progress, Optional<Milestone> milestone) {
        int streak = progress.currentStreak();
        String nudge;
        if (progress.totalCheckIns() == 0) {
            nudge = "You haven't checked in yet. Check in this week to start your streak.";
        } else if (progress.checkedInThisWeek()) {
            nudge = "You've checked in this week: that's " + count(streak, "week") + " in a row. Keep it going next week.";
        } else if (streak > 0) {
            nudge = "You're on a " + streak + "-week streak. Check in this week to make it " + (streak + 1) + ".";
        } else {
            nudge = "Your streak has reset, but you've checked in " + count(progress.totalCheckIns(), "time")
                    + " so far. Check in this week to start a new one.";
        }
        return milestone.map(m -> nudge + " Your milestone for " + NudgePrompt.monthName(m.getMonth())
                + ": " + m.getTitle()).orElse(nudge);
    }

    // (1, "week") → "1 week", (3, "week") → "3 weeks"
    private static String count(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }
}
