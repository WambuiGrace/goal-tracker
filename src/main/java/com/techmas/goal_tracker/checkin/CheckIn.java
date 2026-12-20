package com.techmas.goal_tracker.checkin;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.techmas.goal_tracker.goal.Goal;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

// A check-in: "how did this week go?" One row per goal per week.
// Many check-ins belong to one goal: that's the @ManyToOne below.

// @Table(uniqueConstraints = ...): a rule for the whole table. No two rows
// may have the same goal_id AND the same week_of. In other words:
// one check-in per goal per week, enforced by the database itself.
@Entity
@JsonPropertyOrder({"id", "goalId", "weekOf", "onTrack", "note", "createdAt"})
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"goal_id", "week_of"}))
public class CheckIn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The connection to the goal. This is the arrow in the diagram.
    // @ManyToOne:       many check-ins point at one goal.
    // optional = false: a check-in can't exist without a goal.
    // fetch = LAZY:     don't load the whole goal from the database
    //                   until some code actually asks for it.
    // @JoinColumn:      the foreign key column is called goal_id.
    // @JsonIgnore:      leave this field out of the JSON. Otherwise every
    //                   check-in would carry a full copy of its goal.
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goal_id")
    private Goal goal;

    // Always the Monday of the week, so "this week" means one row.
    // LocalDate is a calendar date with no time of day: 2026-12-07.
    @Column(name = "week_of", nullable = false)
    private LocalDate weekOf;

    // Was the week on track? true or false, never empty.
    @Column(nullable = false)
    private boolean onTrack;

    // A few words about the week. Optional.
    @Column(length = 1000)
    private String note;

    // The exact moment the check-in was saved.
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    // The empty constructor JPA needs, same as in Goal.
    protected CheckIn() {}

    public CheckIn(Goal goal, LocalDate weekOf, boolean onTrack, String note) {
        this.goal = goal;
        this.weekOf = weekOf;
        this.onTrack = onTrack;
        this.note = note;
    }

    public Long getId() { return id; }
    public Goal getGoal() { return goal; }

    // The JSON shows just the goal's id ("goalId": 1) instead of the whole goal.
    public Long getGoalId() { return goal.getId(); }

    public LocalDate getWeekOf() { return weekOf; }

    // For a true/false field the getter starts with "is", not "get".
    public boolean isOnTrack() { return onTrack; }

    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}