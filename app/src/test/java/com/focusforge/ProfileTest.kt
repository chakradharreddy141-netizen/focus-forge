package com.focusforge

import com.focusforge.domain.engine.*
import com.focusforge.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ProfileTest {
    private val now = Instant.parse("2026-01-01T09:00:00Z")
    private val app = BlockRule(2, "com.example", "Example", BlockType.FULL_APP)
    private val reels = BlockRule(3, "com.instagram.android", "Instagram", BlockType.FEATURE_ONLY,
        featureTargets = listOf(FeatureTarget.REELS))

    @Test fun workAppliesToSelectedRulesOnly() {
        val rules = listOf(app, reels)
        val saved = scheduleEdits(listOf(reels), rules, Profile.WORK, now)!!.single()
        assertEquals(reels.featureTargets, saved.featureTargets)
        assertEquals(5, saved.daysOfWeek.size)
        assertTrue(saved.daysOfWeek.contains(DayOfWeek.MONDAY))
        assertFalse(saved.daysOfWeek.contains(DayOfWeek.SUNDAY))
    }

    @Test fun lockOrConcurrentChangeRejectsEntireBatch() {
        val rules = listOf(app, reels)
        assertNull(scheduleEdits(rules, listOf(app, reels.copy(isEnabled = false)), Profile.WORK, now))
        val locked = listOf(app.copy(isNuclearMode = true), reels)
        assertNull(scheduleEdits(locked, locked, Profile.SLEEP, now))
        assertNull(scheduleEdits(rules, listOf(reels), Profile.STUDY, now))
    }

    @Test fun overnightScheduleCoversBothSidesOfMidnight() {
        val rule = scheduleEdits(listOf(app), listOf(app), Profile.SLEEP, now)!!.single()
        fun due(hour: Int) = BlockRuleEngine.isWithinSchedule(rule.scheduleStart, rule.scheduleEnd,
            rule.daysOfWeek, LocalTime.of(hour, 0), DayOfWeek.SUNDAY)
        assertTrue(due(23))
        assertTrue(due(6))
        assertFalse(due(12))
    }

    @Test fun allDayClearsHoursAndPreservesChallenge() {
        val rules = listOf(app.copy(scheduleStart = LocalTime.NOON, scheduleEnd = LocalTime.MAX), reels)
        val updated = scheduleEdits(rules, rules, Profile.ALWAYS, now)
        assertEquals(listOf(app, reels), updated)
    }
}
