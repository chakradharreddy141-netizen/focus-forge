package com.focusforge

import com.focusforge.domain.analytics.*
import com.focusforge.domain.engine.*
import com.focusforge.domain.model.*
import com.focusforge.ui.DailyPlan
import com.focusforge.ui.Trigger
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class Release300Test {
    private val day = LocalDate.of(2026, 12, 18)
    private val utc = ZoneOffset.UTC
    private fun pass(back: Long, hour: Int, minute: Int = 0) = BehaviorEvent(
        eventType = BehaviorEventType.APP_UNLOCKED, packageName = "clock", appName = "Clock",
        timestamp = day.minusDays(back).atTime(hour, minute).toInstant(utc))

    @Test fun oneLaunchEvenAfterTheOldCooldown() {
        val gate = EncounterGate()
        val scan = gate.snapshot(0)!!
        val ticket = gate.claim(scan, 20)!!
        assertNull(gate.snapshot(1200))
        gate.visible(ticket)
        assertNull(gate.claim(scan, 1400))
        assertNull(gate.snapshot(65000))
    }

    @Test fun staleScansCannotReopenButAGenuineReturnCan() {
        val gate = EncounterGate()
        val scan = gate.snapshot(0)!!
        val ticket = gate.claim(scan, 1)!!
        gate.visible(ticket)
        gate.release(ticket)
        assertNull(gate.claim(scan, 62))
        val next = gate.claim(gate.snapshot(63)!!, 64)!!
        gate.release(ticket)
        assertNull(gate.snapshot(65))
        gate.release(next)
        assertNotNull(gate.snapshot(66))
    }

    @Test fun droppedAndroidLaunchDoesNotPermanentlyDisableProtection() {
        val gate = EncounterGate()
        gate.claim(gate.snapshot(2)!!, 10)
        assertNull(gate.snapshot(5009))
        assertNotNull(gate.snapshot(5010))
    }

    @Test fun practiceUsesUniqueDatesOnly() {
        val previous = day.minusDays(1)
        val all = practiceDays(day, mapOf(day to 10, previous to 9, day.plusDays(1) to 20),
            setOf(day, previous, day.plusDays(1)), setOf(day, day.minusDays(15)))
        assertEquals(3, all.all.size)
        assertEquals(1, all.focus.size)
        assertEquals(2, all.within(day.minusDays(6),day).all.size)
        assertEquals(2, all.within(day.minusDays(6),day).freedom.size)
    }

    @Test fun noEvidenceDoesNotAwardProgress() {
        assertTrue(practiceDays(day, emptyMap(), emptySet(), emptySet()).all.isEmpty())
        assertNull(nextExperiment(day, emptyList(), emptyMap(), 0, 10, utc))
    }

    @Test fun homeFollowsGoalWithManualOverride() {
        assertTrue(DailyPlan(25, "Anytime", Trigger.NIGHT).protectFirst(true))
        assertFalse(DailyPlan(25, "Anytime", Trigger.WAKE, "focus").protectFirst(true))
        assertTrue(DailyPlan(25, "Anytime", Trigger.STUCK, "protect").protectFirst(false))
        assertFalse(DailyPlan(25, "Anytime", Trigger.NIGHT).protectFirst(false))
    }

    @Test fun twoRepeatedOpensOnOneDayDoNotBecomeATrend() {
        val once = listOf(pass(0, 10), pass(0, 10, 12))
        assertNull(nextExperiment(day, once, emptyMap(), 0, 25, utc))
        assertTrue(nextExperiment(day, once + listOf(pass(3, 10),pass(3, 10, 10)),
            emptyMap(), 0, 25, utc)!!.evidence.contains("30 minutes"))
    }

    @Test fun interruptionsTakePriorityOverStrongerBlocks() {
        assertTrue(nextExperiment(day, emptyList(), mapOf(day.minusDays(6) to 18), 2, 25, utc)!!
            .action.contains("narrowing"))
    }

    @Test fun eveningSuggestionUsesObservedTimesOnly() {
        val logs = listOf(pass(0,22),pass(1,21),pass(2,22),pass(3,23))
        assertTrue(nextExperiment(day,logs,emptyMap(),0,25,utc)!!.action.contains("Wind down"))
        assertNull(nextExperiment(day.plusDays(7),logs,emptyMap(),0,25,utc))
    }

    @Test fun aComebackIsOfferedOnlyAfterTwoFullDaysOff() {
        assertNull(nextExperiment(day,emptyList(),mapOf(day.minusDays(2) to 20),0,25,utc))
        assertTrue(nextExperiment(day,emptyList(),mapOf(day.minusDays(3) to 20),0,25,utc)!!.action.contains("Five"))
    }

    @Test fun overnightRemainsAttachedToTheStartDay() {
        val days = setOf(DayOfWeek.FRIDAY)
        fun at(hour: Int, day: DayOfWeek) = BlockRuleEngine.isWithinSchedule(
            LocalTime.of(22,0), LocalTime.of(7,0), days, LocalTime.of(hour,0), day)
        assertTrue(at(23, DayOfWeek.FRIDAY))
        assertTrue(at(3, DayOfWeek.SATURDAY))
        assertFalse(at(3, DayOfWeek.FRIDAY))
        assertFalse(at(8, DayOfWeek.SATURDAY))
    }
}
