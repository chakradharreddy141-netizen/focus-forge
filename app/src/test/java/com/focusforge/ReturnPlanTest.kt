package com.focusforge

import com.focusforge.domain.analytics.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReturnPlanTest {
    private val now = LocalDate.of(2028, 3, 1)
    @Test fun newUser() = assertNull(returnGap(now, emptyMap()))
    @Test fun oneRestDay() = assertNull(returnGap(now, mapOf(now.minusDays(2) to 10)))
    @Test fun gapIgnoresEmptyAndFuture() = assertEquals(2L, returnGap(now,
        mapOf(now.minusDays(3) to 4, now to 0, now.plusDays(1) to 22)))
    @Test fun restartClearsPrompt() = assertNull(returnGap(now, mapOf(now.minusDays(7) to 10, now to 1)))
    @Test fun rollingMonth() {
        val trail = focusTrail(now, mapOf(now.minusDays(28) to 99, now.minusDays(1) to 8, now to -1))
        assertEquals(28, trail.size)
        assertEquals(8, trail.values.sum())
        assertEquals(now, trail.keys.last())
    }
}
