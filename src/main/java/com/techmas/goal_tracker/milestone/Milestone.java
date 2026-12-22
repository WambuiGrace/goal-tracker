package com.techmas.goal_tracker.milestone;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.techmas.goal_tracker.goal.Goal;
import jakarta.persistence.*;

// A milestone: one step towards a goal, for one month of 2027.
// Many milestones belong to one goal, the same way check-ins do.

// The unique rule: no two rows with the same goal_id AND the same month_number.
// In other words: one milestone per goal per month.
@Entity
@JsonPropertyOrder({"id", "goalId", "month", "title", "done"})
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"goal_id", "month_number"}))
public class Milestone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The goal it belongs to. Same as in CheckIn: many milestones, one goal,
    // and left out of the JSON so each milestone doesn't carry a copy of its goal.
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goal_id")
    private Goal goal;

    // 1 = January ... 12 = December.
    // In Java it's "month", but the column is called month_number:
    // MONTH is a reserved word in the H2 database, so it can't be a column name.
    @Column(name = "month_number", nullable = false)
    private int month;

    // What to do that month, in one short line.
    @Column(nullable = false, length = 200)
    private String title;

    // Ticked off or not. Every milestone starts as not done.
    @Column(nullable = false)
    private boolean done;

    // The empty constructor JPA needs, same as in Goal and CheckIn.
    protected Milestone() {}

    public Milestone(Goal goal, int month, String title) {
        this.goal = goal;
        this.month = month;
        this.title = title;
    }

    public Long getId() { return id; }
    public Goal getGoal() { return goal; }

    // The JSON shows just the goal's id ("goalId": 1) instead of the whole goal.
    public Long getGoalId() { return goal.getId(); }

    public int getMonth() { return month; }
    public String getTitle() { return title; }
    public boolean isDone() { return done; }
}