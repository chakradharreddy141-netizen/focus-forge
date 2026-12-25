package com.focusforge

import com.focusforge.domain.analytics.*
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.*
import com.focusforge.domain.model.BehaviorEventType.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class Release310Test {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val fri = LocalDate.of(2026, 12, 25)
    private val sat = fri.plusDays(1)
    private val noon = fri.atTime(12, 0).atZone(zone).toInstant()
    private fun exit(time: Instant) = LedgerChoice(time, URGE_RESISTED)
    private fun focus(start: Instant, duration: Int) = FocusSession(
        completedMinutes = duration, startedAt = start, status = SessionStatus.COMPLETED)

    @Test fun missedFridayAndPaidSaturdayRepairExactlyOnce() {
        val choices = listOf(exit(noon), exit(noon.plusSeconds(86400)))
        val saturday = DailyProgressLog(sat, baseXp = 10, totalXpEarnedToday = 10, resistedCount = 1)
        val old = listOf(DailyProgressLog(fri), saturday)
        val changes = reconcileDays(sat, zone, old, choices, emptyList(), emptyList())
        assertEquals(fri, changes.single().date)
        val result = changes + saturday
        assertEquals(20, result.sumOf { it.totalXpEarnedToday })
        assertTrue(reconcileDays(sat, zone, result, choices, emptyList(), emptyList()).isEmpty())
    }

    @Test fun repeatedChoicesUpdateCountsAndNeverFarmPoints() {
        val old = DailyProgressLog(fri, baseXp = 10, totalXpEarnedToday = 10, resistedCount = 1)
        val choices = List(12) { exit(noon.plusSeconds(it.toLong())) } + LedgerChoice(noon, APP_UNLOCKED)
        val day = reconcileDays(fri, zone, listOf(old), choices, emptyList(), emptyList(), fri).single()
        assertEquals(12, day.resistedCount)
        assertEquals(1, day.unlockedCount)
        assertEquals(10, day.totalXpEarnedToday)
    }

    @Test fun redirectsDoNotScoreAndPassesDoNotCountAsExits() {
        val rows = listOf(LedgerChoice(noon, AUTO_REDIRECT), LedgerChoice(noon, APP_UNLOCKED))
        val day = reconcileDays(fri, zone, emptyList(), rows, emptyList(), emptyList()).single()
        assertEquals(0, day.totalXpEarnedToday)
        assertEquals(0, day.resistedCount)
        assertEquals(1, day.unlockedCount)
    }

    @Test fun crossingMidnightCreditsBothDatesAndFinishesOnTheStartDate() {
        val boundary = sat.atStartOfDay(zone).toInstant()
        val data = listOf(exit(boundary.minusMillis(1)), exit(boundary))
        val rows = reconcileDays(sat, zone, emptyList(), data,
            listOf(focus(boundary.minusSeconds(60), 10)), emptyList())
        assertEquals(listOf(40, 10), rows.map { it.totalXpEarnedToday })
        assertEquals(listOf(10, 0), rows.map { it.focusMinutes })
    }

    @Test fun fallbackHourIsOneCalendarDay() {
        val ny = ZoneId.of("America/New_York")
        val hour = LocalDateTime.of(2026, 11, 1, 1, 30).atZone(ny)
        val both = listOf(hour.withEarlierOffsetAtOverlap(), hour.withLaterOffsetAtOverlap())
        val day = reconcileDays(fri, ny, emptyList(), both.map { exit(it.toInstant()) },
            emptyList(), emptyList()).single()
        assertEquals(2, day.resistedCount)
        assertEquals(10, day.totalXpEarnedToday)
    }

    @Test fun oldAwardsNotesAndUnrelatedFieldsSurviveReconciliation() {
        val log = DailyProgressLog(fri, baseXp = 170, questXp = 10, totalXpEarnedToday = 180,
            screenMinutes = 77, completedQuestIds = listOf("legacy"), offlineQuestNote = "Coffee")
        val repaired = reconcileDays(fri, zone, listOf(log), listOf(exit(noon)), emptyList(), emptyList()).single()
        assertEquals(180, repaired.totalXpEarnedToday)
        assertEquals(77, repaired.screenMinutes)
        assertTrue("legacy" in repaired.completedQuestIds)
        assertEquals("Coffee", repaired.offlineQuestNote)
        assertEquals(repaired.totalXpEarnedToday, repaired.baseXp + repaired.questXp)
    }

    @Test fun archivedMonthOfActivityIsStableOnReplay() {
        val choices = List(30) { exit(noon.minusSeconds(86400L * it)) }
        val rows = reconcileDays(fri, zone, emptyList(), choices, emptyList(), emptyList())
        assertEquals(300, rows.sumOf { it.totalXpEarnedToday })
        assertEquals(RankSystem.rankForXp(300).currentRank.title, rows.last().rankTitleAtEnd)
        assertTrue(reconcileDays(fri, zone, rows, choices.reversed(), emptyList(), emptyList()).isEmpty())
    }

    @Test fun bonusesAreReconstructedInDayOrderAndFutureDaysAreHeld() {
        val sessions = List(5) { focus(noon.minusSeconds(it * 86400L), 10) } + focus(noon.plusSeconds(86400), 10)
        val rows = reconcileDays(fri, zone, emptyList(), emptyList(), sessions, emptyList())
        assertEquals(listOf(30, 30, 45, 45, 60), rows.map { it.totalXpEarnedToday })
    }

    @Test fun earnedStepsAndNotesAndReturnAtFifteenMinutesCountOnce() {
        val rows = reconcileDays(fri, zone, listOf(DailyProgressLog(fri, offlineQuestNote = "Cooked")),
            listOf(exit(noon)), listOf(focus(noon.plusSeconds(900), 5)), listOf(DailyStepLog(fri, 6000)))
        assertEquals(99, rows.single().totalXpEarnedToday)
    }

    @Test fun comebackAfterTwoDaysAwayRequiresCompletedMinutes() {
        val old = DailyProgressLog(fri.minusDays(3), focusMinutes = 5, baseXp = 5, totalXpEarnedToday = 5)
        val rows = reconcileDays(fri, zone, listOf(old), emptyList(), listOf(focus(noon, 5),
            focus(noon.minusSeconds(86400), 25).copy(status = SessionStatus.ACTIVE)), emptyList(), fri)
        assertEquals(15, rows.single().totalXpEarnedToday)
    }

    @Test fun unansweredDaysAreNeutralAndNoTimerAdviceForBlockers() {
        val reports = mapOf(fri to false, fri.minusDays(2) to true, fri.minusDays(7) to false, sat to true)
        assertEquals(RoutineWeek(1, 1, 5), routineWeek(fri, reports))
        val timer = Coaching("Short sessions", "Try five minutes", ReviewAction.FOCUS)
        assertNull(weeklySuggestion(fri, reports, timer, true))
        assertEquals(timer, weeklySuggestion(fri, reports, timer, false))
        assertEquals(ReviewAction.HOURS, weeklySuggestion(fri, (1L..3).associate { fri.minusDays(it) to false }, timer, true)?.target)
        assertEquals(ReviewAction.LIGHTER, weeklySuggestion(fri, (1L..5).associate { fri.minusDays(it) to true }, null, true)?.target)
    }

    @Test fun matchingWeekdaysExcludeMissingInvalidAndPartialDays() {
        val days = (0L..14).associate { fri.minusDays(it) to if (it < 8) 50 else 80 }.toMutableMap()
        days[fri.minusDays(1)] = 0
        days[fri.minusDays(9)] = 1500
        days.remove(fri.minusDays(10))
        days.remove(fri.minusDays(4))
        assertEquals(PairedWeek(3, 80, 50), pairedWeek(fri, days))
        days.remove(fri.minusDays(5))
        assertNull(pairedWeek(fri, days))
    }

    @Test fun endingOnePassPreservesRenewalsAndOtherPasses() {
        val manager = UnlockSessionManager()
        manager.grantAppPass("clock", 1)
        val old = manager.currentPasses().single()
        manager.grantAppPass("clock", 5)
        manager.grantSitePass("example.org", 1)
        assertFalse(manager.end(old))
        val passes = manager.currentPasses()
        assertTrue(manager.end(passes.first()))
        assertTrue(manager.isAppUnlocked("clock"))
        assertFalse(manager.isSiteUnlocked("example.org"))
        assertTrue(manager.currentPasses(passes.last().expiresAt).isEmpty())
    }
}
