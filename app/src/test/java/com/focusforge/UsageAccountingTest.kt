package com.focusforge

import com.focusforge.data.usage.UsageStatsCalculator as Calc
import com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Product requirement: adding time to one continuous session cannot erase earlier minutes. */
class UsageAccountingTest {
    private val pkg = "example.reader"

    private fun minutes(length: Int, closed: Boolean): Int {
        val end = length * 60_000L
        val events = mutableListOf(RawUsageEvent(pkg, "Reader", Calc.EVENT_ACTIVITY_RESUMED, 0L))
        if (closed) events.add(RawUsageEvent(pkg, "Reader", Calc.EVENT_ACTIVITY_PAUSED, end))
        return Calc.calculate(events, end, attributeOpenToWindowEnd = true)[pkg]?.totalMinutes ?: 0
    }

    @Test fun creditsShortOpenSession() {
        assertEquals(30, minutes(30, false))
    }

    @Test fun closedTwoHourSessionRetainsItsDuration() {
        assertEquals(120, minutes(120, true))
    }

    @Test fun openSessionDoesNotLoseTimeAtTwoHours() {
        val before = minutes(119, false)
        val after = minutes(120, false)
        assertTrue("119 min -> $before credited, 120 min -> $after credited", before >= 119 && after >= before)
    }

    @Test fun closedSessionDoesNotLoseTimeAtEightHours() {
        val before = minutes(479, true)
        val after = minutes(480, true)
        assertTrue("479 min -> $before credited, 480 min -> $after credited", before >= 479 && after >= before)
    }
    @Test fun midnightCarryDoesNotCountAnotherOpen() {
        val stats = Calc.calculate(listOf(
            RawUsageEvent(pkg, "A", 1, 0),
            RawUsageEvent(pkg, "A", 2, 120000)
        ), 120000, true, windowStartMs = 60000).getValue(pkg)
        assertEquals(1, stats.totalMinutes)
        assertEquals(0, stats.openCount)
    }
}
