package com.focusforge

import com.focusforge.domain.analytics.PersonalityAnalyzer
import com.focusforge.domain.analytics.RemedyCategory
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.engine.ChallengeProblemGenerator
import com.focusforge.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

class PersonalityAndChallengeTest {

    @Test
    fun `math problem generator covers all operations and difficulties with positive integers`() {
        for (op in MathOperation.entries) {
            for (diff in ChallengeDifficulty.entries) {
                val prob = ChallengeProblemGenerator.generate(op, diff, Random(123))
                assertTrue("Expected positive answer for $op/$diff: $prob", prob.answer > 0)
                assertTrue("Expected non-blank prompt", prob.prompt.endsWith("= ?"))
            }
        }
    }

    @Test
    fun `math subtraction never produces negative answers`() {
        repeat(50) { seed ->
            ChallengeDifficulty.entries.forEach { diff ->
                val prob = ChallengeProblemGenerator.generate(MathOperation.SUBTRACTION, diff, Random(seed))
                assertTrue("Negative subtraction result: ${prob.prompt} -> ${prob.answer}", prob.answer >= 0)
            }
        }
    }

    @Test
    fun `personality analyzer aggregates screen time steps unblock churn and remedies`() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 9)
        val ts1 = today.atTime(22, 30).atZone(zone).toInstant()
        val ts2 = today.atTime(23, 15).atZone(zone).toInstant()

        val usageLogs = listOf(
            UsageLog(packageName = "com.google.android.youtube", appName = "YouTube", date = today, totalMinutes = 140, openCount = 18, blockedCount = 5),
            UsageLog(packageName = "com.instagram.android", appName = "Instagram", date = today, totalMinutes = 95, openCount = 12, blockedCount = 4),
            UsageLog(packageName = "com.google.android.youtube", appName = "YouTube", date = today.minusDays(1), totalMinutes = 100, openCount = 10, blockedCount = 2)
        )

        val journals = listOf(
            JournalEntry(packageName = "com.google.android.youtube", timestamp = ts1, reason = "Just bored scrolling", mood = JournalMood.BORED),
            JournalEntry(packageName = "com.instagram.android", timestamp = ts2, reason = "Reply to DM", mood = JournalMood.HABIT)
        )

        val events = listOf(
            BehaviorEvent(eventType = BehaviorEventType.APP_UNLOCKED, packageName = "com.google.android.youtube", appName = "YouTube", detail = "Just bored scrolling", mood = JournalMood.BORED, stepsEarned = 25, timestamp = ts1),
            BehaviorEvent(eventType = BehaviorEventType.APP_UNLOCKED, packageName = "com.instagram.android", appName = "Instagram", detail = "Reply to DM", mood = JournalMood.HABIT, timestamp = ts2),
            BehaviorEvent(eventType = BehaviorEventType.URGE_RESISTED, packageName = "com.instagram.android", appName = "Instagram", detail = "REELS", timestamp = ts1),
            BehaviorEvent(eventType = BehaviorEventType.BLOCK_ADDED, packageName = "com.google.android.youtube", appName = "YouTube", detail = "FULL_APP", timestamp = ts1),
            BehaviorEvent(eventType = BehaviorEventType.BLOCK_DISABLED, packageName = "com.google.android.youtube", appName = "YouTube", detail = "FULL_APP", timestamp = ts1),
            BehaviorEvent(eventType = BehaviorEventType.BLOCK_ENABLED, packageName = "com.google.android.youtube", appName = "YouTube", detail = "FULL_APP", timestamp = ts2),
            BehaviorEvent(eventType = BehaviorEventType.BLOCK_REMOVED, packageName = "com.google.android.youtube", appName = "YouTube", detail = "FULL_APP cleared", timestamp = ts2),
            BehaviorEvent(eventType = BehaviorEventType.BLOCK_DISABLED, packageName = "com.instagram.android", appName = "Instagram", detail = "FEATURE:REELS", timestamp = ts2)
        )

        val stepLogs = listOf(
            DailyStepLog(date = today, totalSteps = 2200, challengeSteps = 25)
        )

        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.of(23, 30),
            zone = zone,
            usageLogs = usageLogs,
            journalEntries = journals,
            behaviorEvents = events,
            stepLogs = stepLogs,
            focusSessions = emptyList(),
            streaks = emptyList()
        )

        assertTrue(report.isEndOfDayWindow)
        assertEquals(235, report.todayScreenTimeMinutes)
        assertEquals(2200, report.todayTotalSteps)
        assertEquals(25, report.todayChallengeSteps)
        assertEquals(3, report.unblockOrClearCountToday)
        assertEquals(2, report.blockAdditionsToday)
        assertEquals("YouTube", report.topChurnedApp)
        assertEquals("High Rule Turnover", report.archetypeTitle)
        assertTrue(report.peakTemptationWindow.contains("Late Night"))
        assertTrue(report.remedies.any { it.category == RemedyCategory.LOCK })
        assertTrue(report.remedies.any { it.category == RemedyCategory.SCHEDULE })
        assertTrue(report.topReasonThemes.isNotEmpty())
    }

    @Test
    fun `usage stats calculator merges consecutive resumes and closes intervals on screen lock`() {
        val events = listOf(
            com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent(
                packageName = "com.example.video",
                className = "PlayerActivity",
                eventType = com.focusforge.data.usage.UsageStatsCalculator.EVENT_ACTIVITY_RESUMED,
                timestampMs = 0L
            ),
            // Consecutive RESUMED inside same activity must preserve the earlier 2m span
            com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent(
                packageName = "com.example.video",
                className = "PlayerActivity",
                eventType = com.focusforge.data.usage.UsageStatsCalculator.EVENT_ACTIVITY_RESUMED,
                timestampMs = 120_000L
            ),
            com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent(
                packageName = "com.example.video",
                className = "PlayerActivity",
                eventType = com.focusforge.data.usage.UsageStatsCalculator.EVENT_ACTIVITY_PAUSED,
                timestampMs = 240_000L
            ),
            // Second session ended abruptly by screen lock 3m later
            com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent(
                packageName = "com.example.video",
                className = "MainActivity",
                eventType = com.focusforge.data.usage.UsageStatsCalculator.EVENT_ACTIVITY_RESUMED,
                timestampMs = 300_000L
            ),
            com.focusforge.data.usage.UsageStatsCalculator.RawUsageEvent(
                packageName = "android",
                className = null,
                eventType = com.focusforge.data.usage.UsageStatsCalculator.EVENT_SCREEN_NON_INTERACTIVE,
                timestampMs = 480_000L
            )
        )

        val result = com.focusforge.data.usage.UsageStatsCalculator.calculate(
            events = events,
            windowEndMs = 600_000L,
            attributeOpenToWindowEnd = true,
            excludedPackage = "com.focusforge"
        )
        val usage = result["com.example.video"]!!
        assertEquals(420_000L, usage.durationMs)
        assertEquals(7, usage.totalMinutes)
        assertEquals(2, usage.openCount)
    }

    @Test
    fun `rank system progresses across 18 tiers with steeper upper spans quests and persistent day history`() {
        val ranks = com.focusforge.domain.analytics.RankSystem.RANKS
        assertEquals(18, ranks.size)
        assertEquals("Bronze 1", ranks.first().title)
        assertEquals("Spartan 3", ranks.last().title)

        val bronzeSpan = ranks[1].minTotalXp - ranks[0].minTotalXp
        val goldSpan = ranks[7].minTotalXp - ranks[6].minTotalXp
        val spartanSpan = ranks[17].minTotalXp - ranks[16].minTotalXp
        assertTrue(bronzeSpan < goldSpan)
        assertTrue(goldSpan < spartanSpan)

        val breakdown = com.focusforge.domain.analytics.RankSystem.calculateDailyXp(
            steps = 7500,
            screenMinutes = 120,
            resistedCount = 4,
            unlockedCount = 0,
            clearedRulesCount = 0,
            activeRulesCount = 3,
            focusMinutes = 60,
            offlineQuestNote = "Read 25 pages before sleep"
        )
        assertEquals(20 + 35 + 55 + 40 + 10, breakdown.questXp)
        assertTrue(breakdown.totalXp > breakdown.baseXp)

        val today = LocalDate.of(2026, 12, 9)
        val priorDays = listOf(
            DailyProgressLog(date = today.minusDays(2), totalXpEarnedToday = 260, rankTitleAtEnd = "Bronze 2"),
            DailyProgressLog(date = today.minusDays(1), totalXpEarnedToday = 280, rankTitleAtEnd = "Silver 1")
        )
        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.of(21, 0),
            usageLogs = listOf(UsageLog(packageName = "com.instagram.android", appName = "Instagram", date = today, totalMinutes = 40)),
            journalEntries = emptyList(),
            behaviorEvents = listOf(
                BehaviorEvent(eventType = BehaviorEventType.URGE_RESISTED, packageName = "com.instagram.android", appName = "Instagram")
            ),
            stepLogs = listOf(DailyStepLog(date = today, totalSteps = 6500)),
            focusSessions = listOf(FocusSession(durationMinutes = 45, completedMinutes = 45, status = SessionStatus.COMPLETED)),
            streaks = emptyList(),
            activeRulesCount = 2,
            offlineQuestNote = "Evening outdoor run",
            historicalLogs = priorDays
        )
        assertEquals(3, report.dayHistory.size)
        assertTrue(report.rankProgress.totalXp > 540)
        assertTrue(report.rankProgress.currentRank.level >= 4)
    }

    @Test
    fun `digital silence app classifier and focus modes map accurately`() {
        assertEquals(AppIntentCategory.DISTRACTING, BlockRuleEngine.classifyAppIntent("com.instagram.android", "Instagram"))
        assertEquals(AppIntentCategory.ESSENTIAL, BlockRuleEngine.classifyAppIntent("com.google.android.dialer", "Phone"))
        assertEquals(AppIntentCategory.NEUTRAL, BlockRuleEngine.classifyAppIntent("com.example.notes", "Notes"))

        val normal = BlockRuleEngine.decisionForFocusMode("YouTube", "com.google.android.youtube", "Reading", FocusBlockMode.NORMAL)
        assertEquals(UnlockChallenge.HOLD, normal.challenge)
        assertEquals(5, normal.holdDurationSec)
        assertFalse(normal.isStrict)

        val focus = BlockRuleEngine.decisionForFocusMode("YouTube", "com.google.android.youtube", "Reading", FocusBlockMode.FOCUS)
        assertEquals(UnlockChallenge.HOLD, focus.challenge)
        assertEquals(15, focus.holdDurationSec)
        assertTrue(focus.isFocusLock)
        assertFalse(focus.isStrict)

        val strict = BlockRuleEngine.decisionForFocusMode("YouTube", "com.google.android.youtube", "Reading", FocusBlockMode.STRICT)
        assertEquals(UnlockChallenge.NONE, strict.challenge)
        assertTrue(strict.isFocusLock)
        assertTrue(strict.isStrict)
    }
}
