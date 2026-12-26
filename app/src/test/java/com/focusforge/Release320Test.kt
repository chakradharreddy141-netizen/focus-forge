package com.focusforge

import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class Release320Test {
    private val today = LocalDate.of(2027, 1, 3)
    private val yesterday = today.minusDays(1)
    private val night = RoutineStamp("Bedtime", "Phone away")
    private val morning = RoutineStamp("Morning", "Until breakfast")
    private val zone = ZoneId.of("Asia/Kolkata")
    private val rule = BlockRule(id = 1, packageName = "clock", appName = "Clock", blockType = BlockType.FULL_APP)

    @Test fun saturdaySurvivesSundayPlanChange() {
        assertEquals(night, stampForDate(yesterday, true, night.encoded, mapOf(today to morning.encoded), morning))
        assertEquals(RoutineStamp.unknown, stampForDate(yesterday, true, null, mapOf(today to morning.encoded), morning))
    }

    @Test fun changedSameDayPlanNeverRewritesAnsweredEntry() {
        assertEquals(night, stampForDate(today, true, night.encoded, mapOf(today to morning.encoded), morning))
        assertEquals(morning, stampForDate(today, false, null, mapOf(today to morning.encoded), night))
    }

    @Test fun backfillFindsLastApplicablePlan() {
        val changes = mapOf(today.minusDays(4) to night.encoded, today to morning.encoded)
        assertEquals(night, stampForDate(yesterday, false, null, changes, morning))
        assertNull(RoutineStamp.decode("invalid"))
    }

    @Test fun noTrendForDifferentRoutinesOrInsufficientData() {
        val stamps = (0L..13L).associate { today.minusDays(it) to if (it < 7) night.encoded else morning.encoded }
        val answers = stamps.keys.associateWith { true }
        assertNull(routineTrend(today, answers, stamps, night))
        assertNull(routineTrend(today, answers.filterKeys { it.dayOfWeek == DayOfWeek.SUNDAY },
            stamps.mapValues { night.encoded }, night))
    }

    @Test fun compareMatchingWeekdaysOnly() {
        val stamps = (0L..13L).associate { today.minusDays(it) to night.encoded }
        val answers = stamps.keys.associateWith { it >= today.minusDays(6) } - yesterday
        val text = routineTrend(today, answers, stamps, night)!!
        assertTrue(text.contains("6 matching weekdays") && text.contains("6 times") && text.contains("0 last week"))
    }

    private fun score(n: Int, exit: Int, days: Int = 0) = RankSystem.calculateDailyXp(
        0, 0, exit, 0, 0, 0, 0, "", planKept = n > 0, priorKeptDays = days)

    @Test fun quietDaysMatchDaysWithRepeatedAttempts() {
        assertEquals(20, score(1,0).totalXp)
        assertEquals(20, score(1,200).totalXp)
        assertEquals(10, score(0,2).totalXp)
        assertEquals(0, score(0,0).totalXp)
        assertEquals(35, score(1,2,4).totalXp)
    }

    @Test fun onlyRecentKnownKeptPlansQualify() {
        assertTrue(canCreditPlan(today, today, true, true))
        assertTrue(canCreditPlan(yesterday, today, true, true))
        assertFalse(canCreditPlan(today.minusDays(2), today, true, true))
        assertFalse(canCreditPlan(today.plusDays(1), today, true, true))
        assertFalse(canCreditPlan(today, today, false, true))
        assertFalse(canCreditPlan(today, today, true, false))
    }

    private fun settle(history: List<DailyProgressLog>) = reconcileDays(today, zone, history,
        emptyList(), emptyList(), emptyList())

    @Test fun oneMonthNoDistractionsAndReplayAreStable() {
        val input = (0L..29L).map {
            DailyProgressLog(today.minusDays(it), completedQuestIds = listOf(RankSystem.QUEST_PLAN))
        }
        val logged = settle(input)
        assertEquals(30, logged.size)
        assertEquals(990, logged.sumOf { it.totalXpEarnedToday })
        assertTrue(settle(logged).isEmpty())
        assertEquals(26, logged.count { RankSystem.QUEST_WEEK in it.completedQuestIds })
    }

    @Test fun oldExitCreditIsToppedUpOnce() {
        val input = DailyProgressLog(yesterday, baseXp = 10, resistedCount = 1, totalXpEarnedToday = 10,
            completedQuestIds = listOf(RankSystem.QUEST_PLAN))
        val result = settle(listOf(input)).single()
        assertEquals(20, result.totalXpEarnedToday)
        assertEquals(20, result.questXp)
        assertEquals(0, result.baseXp)
        assertTrue(settle(listOf(result)).isEmpty())
    }

    @Test fun retroactiveCheckInCanUnlockTodayWithoutCountingTwice() {
        val logs = (0L..4L).map { DailyProgressLog(today.minusDays(it),
            completedQuestIds = listOf(RankSystem.QUEST_PLAN), totalXpEarnedToday = 20, questXp = 20) }
        val result = settle(logs).single()
        assertEquals(today, result.date)
        assertEquals(35, result.totalXpEarnedToday)
    }

    @Test fun interruptedWeeksCannotClaimTheBonus() {
        val logs = listOf(0L, 2L, 4L, 6L, 7L).map { DailyProgressLog(today.minusDays(it),
            completedQuestIds = listOf(RankSystem.QUEST_PLAN)) }
        assertEquals(20, settle(logs).last().totalXpEarnedToday)
    }

    @Test fun oldTitleAndPointsRemainStableUnderNewNames() {
        assertEquals(18, RankSystem.RANKS.map { it.displayTitle }.distinct().size)
        assertEquals("First light III", RankSystem.rankForXp(300).currentRank.displayTitle)
        assertEquals("Bronze 3", RankSystem.rankForXp(300).currentRank.title)
        assertEquals("Aurora III", RankSystem.rankForXp(21750).currentRank.displayTitle)
    }

    @Test fun availabilityAlwaysWinsAndConfirmationExpires() {
        val t = 2000000000L
        assertEquals(Evidence.UNAVAILABLE, recentEvidence(false,t,t,t,t))
        assertEquals(Evidence.UNTESTED, recentEvidence(true,t,t-604800000L,0,0))
        assertEquals(Evidence.UNTESTED, recentEvidence(true,t,t+1,t+2,t+3))
        assertEquals(Evidence.CONFIRMED, recentEvidence(true,t,t-1,0,0))
        assertEquals(Evidence.FAILED, recentEvidence(true,t,-t,0,t))
        assertEquals(Evidence.REDIRECT, recentEvidence(true,t,0,t,0))
        assertEquals(Evidence.SHIELD, recentEvidence(true,t,0,0,t))
    }

    @Test fun appVersionTargetAndScheduleInvalidateConfirmation() {
        assertNotEquals(rule.evidenceId(4), rule.evidenceId(5))
        assertNotEquals(rule.evidenceId(4), rule.copy(scheduleStart = LocalTime.NOON).evidenceId(4))
        val feed = rule.copy(blockType = BlockType.FEATURE_ONLY, featureTargets = listOf(FeatureTarget.SHORTS))
        assertNotEquals(feed.evidenceId(4), rule.evidenceId(4))
        assertEquals(listOf("clock/SHORTS"), feed.signalKeys())
        assertEquals(listOf("clock/APP"), rule.signalKeys())
    }

    @Test fun personalFeedbackRespectsMissingDaysAndChangedPlans() {
        val rows = (0L..5L).map { DailyCheck(today.minusDays(it), if (it < 3) 5 else 45, false, null, it < 3) }
        val stamps = rows.associate { it.day to night.encoded }
        assertNull(reviewObservation(rows, stamps, morning))
        assertNull(reviewObservation(rows.drop(1), stamps, night))
        val result = reviewObservation(rows, stamps, night)!!
        assertTrue(result.contains("5 min") && result.contains("45 min"))
        assertTrue(reviewObservation(rows.map { it.copy(worked = false) }, stamps, night)!!.contains("missed blocks"))
        assertTrue(reviewObservation(rows.map { it.copy(interrupted = true) }, stamps, night)!!.contains("useful task"))
    }
}
