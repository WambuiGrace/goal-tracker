package com.techmas.goal_tracker.goal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// The repository: how the app saves and loads goals.
//
// It's an interface: a list of methods with no code inside them.
// We never write the class behind it. Spring writes it for us when the
// app starts, including the SQL.
//
// "extends JpaRepository<Goal, Long>" means: a repository for Goal,
// whose id is a Long. That one line gives us save, findById, findAll,
// delete and more, for free.
public interface GoalRepository extends JpaRepository<Goal, Long> {

    // One extra method of our own. Spring reads the NAME and writes the
    // query from it: find all goals, ordered by id, ascending (1, 2, 3...).
    List<Goal> findAllByOrderByIdAsc();
}