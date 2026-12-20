package com.focusforge

import com.focusforge.domain.analytics.earnedDays
import com.focusforge.domain.analytics.weeklyReview
import org.junit.Assert.*
import com.focusforge.domain.analytics.routineInsight
import com.focusforge.domain.analytics.repeatedDistraction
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

    @Test fun restartsCannotCreateARoutine() {
        assertNull(routineInsight(today, List(5) { today.atTime(7, it) }))
        assertNull(routineInsight(today, listOf(today.atTime(7, 1), today.minusDays(1).atTime(8, 0),
            today.minusDays(14).atTime(7, 0))))
    }

    @Test fun timeAdviceRequiresAClearLeader() {
        val mornings = (0L..2L).map { today.minusDays(it).atTime(8, 0) }
        assertEquals("morning", routineInsight(today, mornings)?.time)
        assertNull(routineInsight(today, mornings + mornings.map { it.plusHours(10) }))
    }

    @Test fun isolatedSpikesDoNotTriggerRecommendations() {
        val data = mapOf(today to mapOf("Chat" to 25), today.minusDays(7) to mapOf("Chat" to 1))
        assertNull(repeatedDistraction(today, data))
        assertNull(repeatedDistraction(today, mapOf(today to mapOf("A" to 1), today.minusDays(1) to mapOf("A" to 1))))
    }

    @Test fun repeatedDaysOutweighSingleDaySpikes() {
        val data = mapOf(today to mapOf("Chat" to 25, "Clips" to 2), today.minusDays(6) to mapOf("Clips" to 1))
        val suggestion = repeatedDistraction(today, data)!!
        assertEquals("Clips", suggestion.app)
        assertEquals(3, suggestion.attempts)
        assertEquals(2, suggestion.days)
    }
}
