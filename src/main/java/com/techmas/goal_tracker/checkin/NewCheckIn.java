package com.techmas.goal_tracker.checkin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

// What someone sends us to check in. A record, like NewGoal:
// a snapshot of a request that we only ever read.
//
// There is no goal id here: it comes from the address (/api/goals/1/check-ins).
public record NewCheckIn(

        // @NotNull: this field must be there.
        // It's "Boolean" with a capital B, not "boolean", on purpose.
        // A capital-B Boolean can be empty (null), so we can tell
        // "they forgot it" apart from "they said false".
        @NotNull(message = "say whether you're on track (true or false)")
        Boolean onTrack,

        // Optional, with a maximum length.
        @Size(max = 1000, message = "note must be 1000 characters or less")
        String note,

        // Optional. Leave it out to check in for this week.
        // @PastOrPresent: today or earlier. No checking in for next week.
        @PastOrPresent(message = "you can't check in for a future week")
        LocalDate date
) {}