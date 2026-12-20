package com.focusforge

import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class FocusPatternsTest {
    private val today = LocalDate.of(2026,1,2)
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun moment(days: Long, hour: Int) = today.minusDays(days).atTime(hour,0).atZone(zone).toInstant()
    private fun event(days: Long, hour: Int, type: BehaviorEventType = BehaviorEventType.APP_UNLOCKED) =
        BehaviorEvent(packageName="test", appName="Test", eventType=type, timestamp=moment(days,hour))

    @Test fun choicesStayWithinLimit() {
        assertEquals(listOf(1), passOptions(1))
        assertEquals(listOf(1,2), passOptions(2))
        assertEquals(listOf(1,3,5,15), passOptions(15))
        assertTrue(passOptions(0).isEmpty())
        for (limit in 1..60) assertTrue(passOptions(limit).all { it in 1..limit })
    }

    @Test fun decisionsUseLocalHoursAndOnlySevenDays() {
        val result = focusPatterns(today, emptyList(), listOf(event(6,0), event(7,1), event(0,6),
            event(0,12), event(0,18), event(0,23, BehaviorEventType.URGE_RESISTED),
            event(0,5, BehaviorEventType.BLOCK_ADDED),event(-1,10)), zone)
        assertEquals(listOf(1,1,1,1), result.windows.map { it.passes })
        assertEquals(1,result.windows.last().resisted)
    }

    @Test fun isolatedSpikeDoesNotTriggerAdvice() {
        assertNull(focusPatterns(today, emptyList(), List(5) { event(0,15) },zone).suggestion)
        val trigger = focusPatterns(today, emptyList(), listOf(event(0,17),event(1,13),event(1,14)),zone)
        assertEquals(2,trigger.suggestion?.distinctDays)
    }

    @Test fun personalRecordsAndWindowAreDistinct() {
        val saved = FocusSession(status=SessionStatus.COMPLETED,completedMinutes=15,startedAt=moment(0,9))
        val result = focusPatterns(today,listOf(saved,saved.copy(completedMinutes=7),
            saved.copy(startedAt=moment(10,7),completedMinutes=20),
            saved.copy(status=SessionStatus.ACTIVE),saved.copy(status=SessionStatus.ABANDONED)),
            emptyList(),zone)
        assertEquals(2,result.finished)
        assertEquals(1,result.abandoned)
        assertEquals(1,result.activeDays)
        assertEquals(22,result.bestDay)
        assertEquals(20,result.longest)
    }

    @Test fun stagesFollowQualifyingDaysAndKeepHighWaterMark() {
        assertEquals("Seed", forestStage(0))
        assertEquals("Grove", forestStage(earnedDays(7,emptyList())))
        assertEquals("Evergreen",forestStage(120))
        assertEquals(8,(0..100).map(::forestStage).distinct().size)
    }
}
