package com.techmas.goal_tracker.goal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// What someone sends us to create a goal: a title and a why.
// There is no id here, because our app picks the id, not the sender.
//
// It's a record: a short way to write a class whose data never changes.
// Java writes the constructor and the methods to read each field for us.
public record NewGoal(

        // Rules for the title. These are the "edge cases" from our Day 2 spec.
        // @NotBlank: can't be missing, empty, or only spaces.
        // @Size:     can't be longer than 100 characters.
        // message:   what we tell the sender if they break the rule.
        @NotBlank(message = "title can't be empty")
        @Size(max = 100, message = "title must be 100 characters or less")
        String title,

        // The why is optional (no @NotBlank), but it still has a maximum length.
        @Size(max = 500, message = "why must be 500 characters or less")
        String why
) {}