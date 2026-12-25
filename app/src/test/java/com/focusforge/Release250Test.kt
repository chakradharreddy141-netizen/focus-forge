package com.focusforge

import com.focusforge.domain.analytics.*
import com.focusforge.domain.engine.*
import com.focusforge.domain.model.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class Release250Test {
    private val today = LocalDate.of(2028, 3, 2)
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(days: Long, hour: Int) = today.minusDays(days).atTime(hour, 0).atZone(zone).toInstant()
    private fun open(days: Long, hour: Int = 19) = BehaviorEvent(eventType = BehaviorEventType.APP_UNLOCKED,
        packageName = "com.example", appName = "Example", timestamp = at(days, hour), mood = JournalMood.BORED)
    private fun saved(days: Long, minutes: Int = 10) = FocusSession(startedAt = at(days, 19), completedMinutes = minutes,
        status = SessionStatus.COMPLETED)
    private fun review(events: List<BehaviorEvent>) = choiceReview(today, events, zone)

    @Test fun singleDayIsNotAPattern() {
        val report = review(List(12) { open(0) })
        assertNull(report.suggested)
        assertNull(report.mood)
    }
    @Test fun rejectSparseAndTiedPatterns() {
        val cluster = listOf(open(0), open(1), open(2), open(3))
        assertNull(review(cluster.take(3)).suggested)
        assertNull(review(cluster + cluster.map { it.copy(timestamp = it.timestamp.minusSeconds(14400)) }).suggested)
        assertEquals(16, review(cluster).suggested!!.hour)
        assertEquals(JournalMood.BORED, review(cluster).mood)
    }
    @Test fun boundariesAndDecisionsOnly() {
        val report = review(listOf(open(6,23),open(7,0),open(13,1),open(14),open(-1),
            open(0).copy(eventType = BehaviorEventType.BLOCK_ENABLED),
            open(0).copy(eventType = BehaviorEventType.URGE_RESISTED)))
        assertEquals(1 to 2, report.recent)
        assertEquals(0 to 2, report.previous)
        assertEquals(1, report.bands.last().passes)
        assertEquals(2, report.bands.first().passes)
    }
    @Test fun repeatsRequireSameAppAndThirtyMinutes() {
        val first = open(0)
        val later = first.copy(timestamp = first.timestamp.plusSeconds(1800))
        assertEquals(1, review(listOf(later, first)).repeatPairs)
        assertEquals(0, review(listOf(first, later.copy(packageName = "another"))).repeatPairs)
        assertEquals(0, review(listOf(first, later.copy(timestamp = later.timestamp.plusSeconds(1)))).repeatPairs)
    }
    @Test fun sevenDayPlanDoesNotChangeDefaultOutsideWindow() {
        val plan = ChoicePlan(today, 20, Replacement.CONNECT, true)
        assertEquals(5, plan.limit(5, today.atTime(19,59)))
        assertEquals(1, plan.limit(5, today.atTime(20,0)))
        assertEquals(1, plan.limit(5, today.plusDays(6).atTime(23,59)))
        assertEquals(5, plan.limit(5, today.plusDays(7).atTime(20,0)))
        assertEquals(5, plan.copy(brief = false).limit(5, today.atTime(20,0)))
    }
    @Test fun splitSessionsCountOnce() {
        val credit = focusCredit(today, listOf(saved(0), saved(1,4), saved(1,6), saved(6), saved(7),
            saved(2).copy(status = SessionStatus.ABANDONED)), emptyList(), zone)
        assertEquals(2, credit.priorDays)
    }
    @Test fun returnRequiresCompletedSessionAfterExit() {
        val exit = open(0).copy(eventType = BehaviorEventType.URGE_RESISTED)
        fun credit(seconds: Long, minutes: Int = 5) = focusCredit(today, listOf(saved(0, minutes).copy(
            startedAt = exit.timestamp.plusSeconds(seconds))), listOf(exit), zone).returned
        assertTrue(credit(900))
        assertFalse(credit(-1))
        assertFalse(credit(901))
        assertFalse(credit(60,4))
    }
    @Test fun oneBonusPerDayWithNoHistoricalLoss() {
        fun points(days: Int, returned: Boolean) = RankSystem.calculateDailyXp(0, 0, 1, 0, 0, 1, 10, "", days, returned)
        assertEquals(40, points(1,false).totalXp)
        assertEquals(65, points(2,true).totalXp)
        // The three-day reward still pays exactly once. Five days adds a separate 2.6 bonus.
        assertEquals(points(2,true).totalXp, points(3,true).totalXp)
        assertEquals(80, points(4,true).totalXp)
        assertEquals(points(4,true), points(6,true))
        assertEquals(1, points(6,true).completedQuestIds.count { it == RankSystem.QUEST_RHYTHM_WEEK })
        assertEquals(1, points(6,true).completedQuestIds.count { it == RankSystem.QUEST_STEADY })
        assertEquals(90, RankSystem.preserveEarned(points(6,true),90).totalXp)
        assertEquals(90, RankSystem.preserveEarned(points(2,true),90).totalXp)
    }
    @Test fun overlappingPlansUseStrongest() {
        assertEquals("Study", BlockRuleEngine.strongestFocus(listOf("Play" to FocusBlockMode.NORMAL,
            "Study" to FocusBlockMode.STRICT, "Work" to FocusBlockMode.FOCUS))!!.first)
    }
    @Test fun expiredOrStalePassCannotCancelReplacement() {
        val manager = UnlockSessionManager()
        manager.grantFeaturePass("demo","SHORTS",1)
        val first = manager.currentPasses().single()
        manager.grantFeaturePass("demo","SHORTS",5)
        assertFalse(manager.end(first))
        assertTrue(manager.end(manager.currentPasses().single()))
        assertFalse(manager.isFeatureUnlocked("demo","SHORTS"))
        manager.grantSitePass("example.org",1)
        assertTrue(manager.currentPasses(Long.MAX_VALUE).isEmpty())
    }
    @Test fun fridayOvernight() {
        val friday = setOf(DayOfWeek.FRIDAY)
        val range = RuleSchedule("Test", LocalTime.of(22,30), LocalTime.of(6,0), friday)
        val rules = listOf(BlockRule(1,"demo","Demo",BlockType.FULL_APP))
        val saved = scheduleEdits(rules, rules, range, Instant.EPOCH)!!.single()
        assertTrue(BlockRuleEngine.isWithinSchedule(saved.scheduleStart,saved.scheduleEnd,saved.daysOfWeek,
            LocalTime.of(4,0),DayOfWeek.SATURDAY))
        assertFalse(BlockRuleEngine.isWithinSchedule(saved.scheduleStart,saved.scheduleEnd,saved.daysOfWeek,
            LocalTime.of(4,0),DayOfWeek.FRIDAY))
    }
}
