package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

// How the app saves and loads check-ins.
// Again, Spring reads each method name and writes the query.
public interface CheckInRepository extends JpaRepository<CheckIn, Long> {

    // "find by goal, order by weekOf, descending":
    // one goal's check-ins, newest week first.
    List<CheckIn> findByGoalOrderByWeekOfDesc(Goal goal);

    // "exists by goal and weekOf": true if this goal already has
    // a check-in for that week.
    boolean existsByGoalAndWeekOf(Goal goal, LocalDate weekOf);

    // "delete by goal": remove every check-in that belongs to this goal.
    void deleteByGoal(Goal goal);
}