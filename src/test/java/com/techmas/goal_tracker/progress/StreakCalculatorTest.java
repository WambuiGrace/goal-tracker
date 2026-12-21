package com.techmas.goal_tracker.progress;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Unit tests. No Spring, no database: just call the method and check the answer.
// Each test is Arrange (set up) → Act (call it) → Assert (check it).
class StreakCalculatorTest {

    // A fixed "today" (Thursday Dec 10, 2026), so these tests pass on any day you run them.
    static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
    static final LocalDate THIS_WEEK = LocalDate.of(2026, 12, 7); // its Monday

    @Test
    @DisplayName("no check-ins → everything is zero")
    void noCheckIns() {
        // Map.of() is an empty Map: a goal nobody has checked in on yet.
        Progress p = StreakCalculator.calculate(Map.of(), TODAY);

        assertThat(p.currentStreak()).isZero();
        assertThat(p.longestStreak()).isZero();
        assertThat(p.onTrackPercent()).isZero();   // and no divide-by-zero error
    }

    @Test
    @DisplayName("3 weeks in a row, including this week → streak of 3")
    void threeWeeksInARow() {
        // weeks(0, 1, 2): this week, last week, and the week before.
        Progress p = StreakCalculator.calculate(weeks(0, 1, 2), TODAY);

        assertThat(p.currentStreak()).isEqualTo(3);
        assertThat(p.checkedInThisWeek()).isTrue();
    }

    @Test
    @DisplayName("haven't checked in yet this week → the streak isn't broken")
    void thisWeekNotDoneYet() {
        // No 0 in the list: nothing for this week yet.
        Progress p = StreakCalculator.calculate(weeks(1, 2), TODAY);

        assertThat(p.currentStreak()).isEqualTo(2);
        assertThat(p.checkedInThisWeek()).isFalse();
    }

    @Test
    @DisplayName("missed last week → streak resets to 0")
    void missedLastWeek() {
        // Nothing this week (0) or last week (1): the chain is broken.
        Progress p = StreakCalculator.calculate(weeks(2, 3, 4), TODAY);

        assertThat(p.currentStreak()).isZero();
        assertThat(p.longestStreak()).isEqualTo(3);   // the old run still counts here
    }

    @Test
    @DisplayName("a gap splits the streak; longest remembers the best run")
    void longestStreakSurvivesAGap() {
        // Two runs with a gap between them: weeks 0–1 (2 long) and weeks 5–8 (4 long).
        Progress p = StreakCalculator.calculate(weeks(0, 1, 5, 6, 7, 8), TODAY);

        assertThat(p.currentStreak()).isEqualTo(2);
        assertThat(p.longestStreak()).isEqualTo(4);
    }

    @Test
    @DisplayName("on-track percent counts only weeks marked on track")
    void onTrackPercent() {
        // Three weeks, all on track... then change last week to "not on track".
        Map<LocalDate, Boolean> weeks = new HashMap<>(weeks(0, 1, 2));
        weeks.put(THIS_WEEK.minusWeeks(1), false);

        Progress p = StreakCalculator.calculate(weeks, TODAY);

        assertThat(p.weeksOnTrack()).isEqualTo(2);
        assertThat(p.onTrackPercent()).isEqualTo(67); // 2 of 3, rounded
    }

    @Test
    @DisplayName("any day of the week maps to that week's Monday")
    void mondayOf() {
        assertThat(StreakCalculator.mondayOf(LocalDate.of(2026, 12, 13))).isEqualTo(THIS_WEEK); // Sunday
        assertThat(StreakCalculator.mondayOf(THIS_WEEK)).isEqualTo(THIS_WEEK);                  // Monday itself
    }

    /** Check-ins (all on track) for the given number of weeks ago. 0 = this week. */
    // "int..." means: accept any number of ints, like weeks(1, 2) or weeks(0, 1, 5, 6).
    // This is a helper, not a test: it has no @Test, so JUnit doesn't run it.
    private static Map<LocalDate, Boolean> weeks(int... weeksAgo) {
        Map<LocalDate, Boolean> result = new HashMap<>();
        for (int w : weeksAgo) result.put(THIS_WEEK.minusWeeks(w), true);
        return result;
    }
}