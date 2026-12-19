package com.focusforge

import com.focusforge.domain.analytics.earnedDays
import com.focusforge.domain.analytics.weeklyReview
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class WeeklyReviewTest {
    private val today = LocalDate.of(2026, 1, 3)
    private val history = (1L..14L).associate { today.minusDays(it) to if (it <= 7) 40 else 50 }

    @Test fun comparesEqualWindowsAcrossYears() {
        val report = weeklyReview(today, history, history, 40)
        assertEquals(70, report.screenReduction)
        assertEquals(-70, report.difference)
        assertEquals(7, report.goalDays)
    }

    @Test fun excludesPartialDay() {
        val report = weeklyReview(today, mapOf(today to 500), mapOf(today to 90), 10)
        assertEquals(0, report.minutes)
        assertNull(report.screenReduction)
        assertNull(report.bestDay)
        assertNull(report.difference)
    }

    @Test fun missingUsageCannotEarnTimeBack() {
        assertNull(weeklyReview(today, emptyMap(), history - today.minusDays(9), 10).screenReduction)
        assertNull(weeklyReview(today, emptyMap(), history + (today.minusDays(2) to 0), 10).screenReduction)
    }

    @Test fun countsActiveDaysSeparatelyFromGoalDays() {
        val report = weeklyReview(today, mapOf(today.minusDays(1) to 9, today.minusDays(6) to 25), emptyMap(), 25)
        assertEquals(2, report.activeDays)
        assertEquals(1, report.goalDays)
        assertEquals(today.minusDays(6), report.bestDay)
    }

    @Test fun medalsSurviveRestAndMissingHistory() {
        assertEquals(3, earnedDays(0, listOf(10, 9, 25, 10, 0)))
        assertEquals(7, earnedDays(7, emptyList()))
    }
}
