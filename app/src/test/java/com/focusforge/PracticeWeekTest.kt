package com.focusforge

import com.focusforge.domain.analytics.*
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeWeekTest {
    private val now = LocalDate.of(2027, 1, 1)
    @Test fun firstWeek() = assertEquals(PracticeWeek(now, 2, 10), suggestedWeek(now, emptyMap(), 50))
    @Test fun excludesPartialAndOldDays() {
        val history = listOf(-8L, -7L, -1L, 0L, 1L).associate { now.plusDays(it) to 25 }
        assertEquals(PracticeWeek(now, 3, 25), suggestedWeek(now, history, 25))
    }
    @Test fun smallBlocksCountOncePerDate() {
        val history = (1L..4L).associate { now.minusDays(it) to 14 }
        assertEquals(PracticeWeek(now, 5, 10), suggestedWeek(now, history, 25))
    }
    @Test fun capsAtSeven() {
        assertEquals(7, suggestedWeek(now, (1L..7L).associate { now.minusDays(it) to 10 }, 10).days)
    }
    @Test fun frozenWindow() {
        val week = PracticeWeek(now, 3, 25)
        val logs = listOf(-1L, 0L, 1L, 6L, 7L).associate { now.plusDays(it) to 25 } + (now.plusDays(2) to 24)
        assertEquals(2, week.score(now.plusDays(1), logs))
        assertEquals(3, week.score(now.plusDays(8), logs))
    }
    @Test(expected = IllegalArgumentException::class)
    fun rejectsImpossibleTarget() { PracticeWeek(now, 8, 25) }
}
