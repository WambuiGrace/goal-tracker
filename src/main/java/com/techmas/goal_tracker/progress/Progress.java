package com.techmas.goal_tracker.progress;

// Everything the app says about how a goal is going.
// A record: we build it once, send it back as JSON, and never change it.
public record Progress (
    int currentStreak,           // weeks in a row you've checked in, up to now       
    int longestStreak,           // your best run ever
    boolean checkedInThisWeek,   // have you done this week's yet?
    int totalCheckIns,           // how many check-ins there are
    int weeksOnTrack,            // how many of them said "on track"
    int onTrackPercent           // weeksOnTrack / totalCheckIns, as 0–100
){}
