package com.techmas.goal_tracker.milestone;

import com.techmas.goal_tracker.goal.Goal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

// How the app saves and loads milestones.
// Like CheckInRepository, Spring reads each method name and writes the query.
public interface MilestoneRepository extends JpaRepository<Milestone, Long> {

    // "find by goal, order by month, ascending":
    // one goal's milestones, January first.
    List<Milestone> findByGoalOrderByMonthAsc(Goal goal);

    // "exists by goal": true if this goal already has milestones.
    boolean existsByGoal(Goal goal);

    // "find by goal and month": this goal's milestone for one month, if it has one.
    Optional<Milestone> findByGoalAndMonth(Goal goal, int month);

    // "delete by goal": remove every milestone that belongs to this goal.
    void deleteByGoal(Goal goal);
}