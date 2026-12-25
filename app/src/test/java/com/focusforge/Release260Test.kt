package com.focusforge

import com.focusforge.data.backup.ArchiveCipher
import com.focusforge.domain.analytics.*
import com.focusforge.domain.engine.*
import com.focusforge.domain.model.*
import com.focusforge.ui.Trigger
import com.focusforge.ui.appliesAt
import com.focusforge.ui.routine
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class Release260Test {
    private val day = LocalDate.of(2026, 12, 25)
    private val utc = ZoneOffset.UTC
    private val noon = day.atTime(12, 0).toInstant(utc)
    private fun event(type: BehaviorEventType, at: Instant = noon) = BehaviorEvent(
        eventType = type, packageName = "test.clock", appName = "Clock", timestamp = at)
    private val sleep = BlockRule(packageName = "test", appName = "Test", blockType = BlockType.FULL_APP,
        scheduleStart = LocalTime.of(22, 0), scheduleEnd = LocalTime.of(7, 0))
    private fun time(hr: Int) = day.atTime(hr, 0).atZone(utc)

    @Test fun overnightRoutineBoundaries() {
        assertEquals("Wind down", sleep.routineLabel())
        assertEquals(time(7), sleep.nextBoundary(time(3)))
        assertEquals(time(22), sleep.nextBoundary(time(15)))
        assertEquals(time(7).plusDays(1), sleep.nextBoundary(time(23)))
    }

    @Test fun previousDayAndStartDays() {
        val friday = sleep.copy(daysOfWeek = setOf(DayOfWeek.FRIDAY))
        assertEquals(time(22), friday.nextBoundary(time(6)))
        assertEquals(time(7).plusDays(1), friday.nextBoundary(time(1).plusDays(1)))
        assertEquals(time(22).plusWeeks(1), friday.nextBoundary(time(8).plusDays(1)))
        assertNull(friday.copy(isEnabled = false).nextBoundary(time(8)))
    }

    @Test fun dailySettingsReflectTheChosenMoment() {
        assertEquals(Profile.SLEEP, Trigger.NIGHT.routine())
        assertFalse(Trigger.NIGHT.appliesAt(13))
        assertTrue(Trigger.NIGHT.appliesAt(23))
        assertTrue(Trigger.NIGHT.appliesAt(2))
        assertEquals(Profile.MORNING, Trigger.WAKE.routine())
        assertFalse(Trigger.WAKE.appliesAt(19))
        assertEquals(Profile.ALWAYS, (null as Trigger?).routine())
    }

    @Test fun repeatedHoldsAreOptionalAndBounded() {
        assertEquals(7, holdSeconds(7, 10, false))
        assertEquals(7, holdSeconds(7, 1, true))
        assertEquals(10, holdSeconds(7, 2, true))
        assertEquals(16, holdSeconds(7, 200, true))
        assertEquals(120, holdSeconds(119, 10, true))
    }

    @Test fun automaticResponsesDoNotCountAsChoicesOrRecovery() {
        val events = List(7) { event(BehaviorEventType.AUTO_REDIRECT) }
        val report = choiceReview(day, events, utc)
        assertEquals(0, report.recent.second)
        assertNull(report.suggested)
        val period = reviewWindow(ChoicePlan(day, 12, Replacement.TASK, false), events, utc)
        assertEquals(7, period.automatic)
        assertEquals(0, period.choices)
        assertEquals(0, practiceRecord(day, emptyList(), events, utc).returns)
    }

    @Test fun windowUsesLocalHourAndExactSevenDays() {
        val plan = ChoicePlan(day, 12, Replacement.REST, true)
        val events = listOf(0, 6, 7, -1).map { event(BehaviorEventType.APP_UNLOCKED, noon.plusSeconds(86400L * it)) } +
            event(BehaviorEventType.URGE_RESISTED, noon.plusSeconds(14400)) + event(BehaviorEventType.BLOCK_ADDED)
        assertEquals(WindowResult(2, 0, 0, 2), reviewWindow(plan, events, utc))
        assertEquals(0, reviewWindow(plan, events, ZoneOffset.ofHours(-5)).choices)
    }

    @Test fun progressDistinguishesPracticeFromReturns() {
        val session = FocusSession(completedMinutes = 6, startedAt = noon.plusSeconds(180), status = SessionStatus.COMPLETED)
        val result = practiceRecord(day, listOf(session, session.copy(startedAt = noon.plusSeconds(900)),
            session.copy(status = SessionStatus.ACTIVE), session.copy(startedAt = noon.minusSeconds(7*86400))),
            listOf(event(BehaviorEventType.URGE_RESISTED)), utc)
        assertEquals(PracticeRecord(2, 1, 6, 1, 1, 0, 0, 12), result)
    }

    @Test fun checkinsExcludeMissingDaysAndUseLatestEdit() {
        val entry = DailyCheck(day, 45, false, null, true)
        val records = listOf(entry, entry.copy(minutes = 0, worked = false),
            entry.copy(day = day.plusDays(1), minutes = 9, worked = true),
            entry.copy(day = day.plusDays(2), minutes = 180, interrupted = true))
        assertEquals(CheckSummary(3, 9, 1, 1, 2, 3), summarizeChecks(records, day, day.plusDays(6)))
        assertNull(summarizeChecks(records, day, day.plusDays(1)).typicalMinutes)
        assertEquals(0, summarizeChecks(records, day.minusDays(7), day.minusDays(1)).days)
    }

    @Test fun recoveryAndConsistencyNeverRequireUnbrokenStreaks() {
        val session = FocusSession(startedAt = noon.minusSeconds(3*86400), completedMinutes = 5, status = SessionStatus.COMPLETED)
        assertFalse(isReturnDay(day, emptyList(), utc))
        assertTrue(isReturnDay(day, listOf(session), utc))
        assertFalse(isReturnDay(day, listOf(session, session.copy(startedAt = noon.minusSeconds(86400))), utc))
        fun score(focus: Int, days: Int, back: Boolean) = RankSystem.calculateDailyXp(
                0,0,0,0,0,0,focus,"", priorFocusDays = days, resumedAfterBreak = back).totalXp
        assertEquals(10, score(5,0,true) - score(5,0,false))
        assertEquals(0, score(4,0,true) - score(4,0,false))
        assertEquals(15, score(10,4,false) - score(10,3,false))
    }

    @Test fun personalArchiveRoundTrip() {
        val data = "private note 🌱 • 33 XP".toByteArray()
        val password = "not a real secret".toCharArray()
        val first = ArchiveCipher.seal(data, password)
        assertArrayEquals(data, ArchiveCipher.open(first, password))
        assertFalse(first.contentEquals(ArchiveCipher.seal(data, password)))
    }

    @Test fun wrongPassphraseAndTruncationCannotRestore() {
        val password = "demonstration".toCharArray()
        val file = ArchiveCipher.seal("example".toByteArray(), password)
        assertTrue(runCatching { ArchiveCipher.open(file, "different password".toCharArray()) }.isFailure)
        assertTrue(runCatching { ArchiveCipher.open(file.copyOf(10), password) }.isFailure)
    }
}
