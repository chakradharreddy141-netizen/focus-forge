package com.focusforge.domain.analytics

import com.focusforge.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

enum class RemedyCategory {
    FRICTION,
    MOVEMENT,
    LOCK,
    SCHEDULE,
    OFFLINE
}

data class ReasonThemeSummary(
    val theme: String,
    val count: Int,
    val sampleNote: String
)

data class BehaviorObservation(
    val title: String,
    val detail: String,
    val isWarning: Boolean
)

data class HabitRemedy(
    val title: String,
    val reason: String,
    val actionStep: String,
    val category: RemedyCategory
)

data class PersonalityAnalysisReport(
    val date: LocalDate,
    val isEndOfDayWindow: Boolean,
    val disciplineScore: Int,
    val archetypeTitle: String,
    val archetypeSummary: String,
    val rankProgress: RankProgress,
    val dailyXp: DailyXpBreakdown,
    val todayProgressLog: DailyProgressLog,
    val dayHistory: List<DailyProgressLog>,
    val todayScreenTimeMinutes: Int,
    val sevenDayAvgMinutes: Int,
    val todayTotalSteps: Int,
    val todayChallengeSteps: Int,
    val blockedCountToday: Int,
    val unlockedCountToday: Int,
    val resistedCountToday: Int,
    val resistanceRatePercent: Int,
    val blockAdditionsToday: Int,
    val unblockOrClearCountToday: Int,
    val topChurnedApp: String?,
    val focusMinutesToday: Int,
    val topMood: JournalMood?,
    val moodBreakdown: Map<JournalMood, Int>,
    val peakTemptationWindow: String,
    val topReasonThemes: List<ReasonThemeSummary>,
    val observations: List<BehaviorObservation>,
    val remedies: List<HabitRemedy>,
    val hasEnoughData: Boolean
)

/**
 * Pure Kotlin offline behavioral analyzer & day-by-day rank progression engine.
 * Combines screen time, steps, unlock reasons, urge resistance, rule turnover,
 * daily quests, and persisted daily history into factual habit insights and 18-tier XP rank.
 */
object PersonalityAnalyzer {

    fun analyze(
        today: LocalDate,
        nowTime: LocalTime,
        zone: ZoneId = ZoneId.systemDefault(),
        usageLogs: List<UsageLog>,
        journalEntries: List<JournalEntry>,
        behaviorEvents: List<BehaviorEvent>,
        stepLogs: List<DailyStepLog>,
        focusSessions: List<FocusSession>,
        streaks: List<Streak>,
        activeRulesCount: Int = 0,
        offlineQuestNote: String = "",
        historicalLogs: List<DailyProgressLog> = emptyList()
    ): PersonalityAnalysisReport {
        val todayLogs = usageLogs.filter { it.date == today }
        val weekStart = today.minusDays(6)
        val weekLogs = usageLogs.filter { !it.date.isBefore(weekStart) && !it.date.isAfter(today) }

        val todayScreenMins = todayLogs.sumOf { it.totalMinutes }
        val distinctDaysWithUsage = weekLogs.map { it.date }.distinct().size.coerceAtLeast(1)
        val sevenDayAvgMins = weekLogs.sumOf { it.totalMinutes } / distinctDaysWithUsage

        val todayStepLog = stepLogs.firstOrNull { it.date == today }
        val totalSteps = maxOf(todayStepLog?.totalSteps ?: 0, todayStepLog?.challengeSteps ?: 0)
        val challengeSteps = todayStepLog?.challengeSteps ?: 0

        val todayEvents = behaviorEvents.filter { it.timestamp.atZone(zone).toLocalDate() == today }
        val todayJournals = journalEntries.filter { it.timestamp.atZone(zone).toLocalDate() == today }

        val unlockEvents = todayEvents.filter { it.eventType == BehaviorEventType.APP_UNLOCKED }
        val resistEvents = todayEvents.filter { it.eventType == BehaviorEventType.URGE_RESISTED }
        val addEvents = todayEvents.filter {
            it.eventType == BehaviorEventType.BLOCK_ADDED || it.eventType == BehaviorEventType.BLOCK_ENABLED
        }
        val unblockClearEvents = todayEvents.filter {
            it.eventType == BehaviorEventType.BLOCK_DISABLED || it.eventType == BehaviorEventType.BLOCK_REMOVED
        }

        val unlockedCount = maxOf(unlockEvents.size, todayJournals.size)
        val resistedCount = resistEvents.size
        val blockedCountToday = maxOf(todayLogs.sumOf { it.blockedCount }, unlockedCount + resistedCount)

        val resistanceDenom = unlockedCount + resistedCount
        val resistanceRate = if (resistanceDenom > 0) {
            ((resistedCount.toFloat() / resistanceDenom.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else if (blockedCountToday > 0 && unlockedCount == 0) {
            100
        } else {
            0
        }

        val focusMinutesToday = focusSessions
            .filter {
                it.status == SessionStatus.COMPLETED &&
                    it.startedAt.atZone(zone).toLocalDate() == today
            }
            .sumOf { it.completedMinutes }

        val moodCounts = mutableMapOf<JournalMood, Int>()
        todayJournals.forEach { entry ->
            moodCounts[entry.mood] = (moodCounts[entry.mood] ?: 0) + 1
        }
        if (todayJournals.isEmpty()) {
            unlockEvents.mapNotNull { it.mood }.forEach { mood ->
                moodCounts[mood] = (moodCounts[mood] ?: 0) + 1
            }
        }
        val topMood = moodCounts.maxByOrNull { it.value }?.key

        val churnByApp = (addEvents + unblockClearEvents).groupingBy { it.appName }.eachCount()
        val topChurnedApp = churnByApp.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key

        val temptationTimestamps = buildList {
            addAll(if (unlockEvents.isEmpty()) todayJournals.map { it.timestamp } else unlockEvents.map { it.timestamp })
            if (isEmpty()) {
                addAll(journalEntries.take(20).map { it.timestamp })
            }
        }
        val peakWindow = computePeakWindow(temptationTimestamps, zone)

        val reasonTexts = buildList {
            todayJournals.forEach { add(it.reason) }
            if (todayJournals.isEmpty()) unlockEvents.filter { it.mood != null && it.detail.isNotBlank() }.forEach { add(it.detail) }
        }
        val reasonThemes = clusterReasons(reasonTexts)

        val effectiveRulesCount = maxOf(activeRulesCount, addEvents.size)
        val persistedTodayNote = offlineQuestNote.ifBlank {
            historicalLogs.firstOrNull { it.date == today }?.offlineQuestNote.orEmpty()
        }

        val hasData = todayScreenMins > 0 || blockedCountToday > 0 || unlockedCount > 0 ||
            resistedCount > 0 || totalSteps > 0 || unblockClearEvents.isNotEmpty() ||
            focusMinutesToday > 0 || persistedTodayNote.isNotBlank()

        val score = computeDailyMomentumScore(
            screenMinutes = todayScreenMins,
            blockedCount = blockedCountToday,
            unlockedCount = unlockedCount,
            resistedCount = resistedCount,
            unblockClearCount = unblockClearEvents.size,
            totalSteps = totalSteps,
            focusMinutes = focusMinutesToday,
            moodCounts = moodCounts,
            hasData = hasData
        )

        val (patternTitle, patternSummary) = summarizeDailyPattern(
            score = score,
            topMood = topMood,
            unblockCount = unblockClearEvents.size,
            unlockedCount = unlockedCount,
            resistedCount = resistedCount,
            screenMinutes = todayScreenMins,
            peakWindow = peakWindow,
            hasData = hasData
        )

        val credit = focusCredit(today, focusSessions, todayEvents, zone)
        val calculated = RankSystem.calculateDailyXp(
            steps = totalSteps,
            screenMinutes = todayScreenMins,
            resistedCount = resistedCount,
            unlockedCount = unlockedCount,
            clearedRulesCount = unblockClearEvents.size,
            activeRulesCount = effectiveRulesCount,
            focusMinutes = focusMinutesToday,
            offlineQuestNote = persistedTodayNote,
            priorFocusDays = credit.priorDays,
            returnedToFocus = credit.returned,
            resumedAfterBreak = isReturnDay(today, focusSessions, zone),
            planKept = historicalLogs.any { it.date == today && RankSystem.QUEST_PLAN in it.completedQuestIds },
            priorKeptDays = historicalLogs.count {
                it.date in today.minusDays(6)..today.minusDays(1) && RankSystem.QUEST_PLAN in it.completedQuestIds
            }
        )

        val dailyXp = RankSystem.preserveEarned(calculated,
            historicalLogs.firstOrNull { it.date == today }?.totalXpEarnedToday ?: 0)
        val priorDays = historicalLogs.filter { it.date < today }
        val cumulativeXp = priorDays.sumOf { it.totalXpEarnedToday } + dailyXp.totalXp
        val rankProgress = RankSystem.rankForXp(cumulativeXp)

        val todayLog = DailyProgressLog(
            date = today,
            baseXp = dailyXp.baseXp,
            questXp = dailyXp.questXp,
            totalXpEarnedToday = dailyXp.totalXp,
            completedQuestIds = dailyXp.completedQuestIds,
            offlineQuestNote = persistedTodayNote,
            rankTitleAtEnd = rankProgress.currentRank.title,
            screenMinutes = todayScreenMins,
            steps = totalSteps,
            resistedCount = resistedCount,
            unlockedCount = unlockedCount,
            focusMinutes = focusMinutesToday
        )

        val mergedHistory = (listOf(todayLog) + priorDays).sortedByDescending { it.date }

        val observations = buildObservations(
            todayScreenMins = todayScreenMins,
            sevenDayAvgMins = sevenDayAvgMins,
            totalSteps = totalSteps,
            challengeSteps = challengeSteps,
            unlockedCount = unlockedCount,
            resistedCount = resistedCount,
            resistanceRate = resistanceRate,
            addCount = addEvents.size,
            unblockClearCount = unblockClearEvents.size,
            topChurnedApp = topChurnedApp,
            topMood = topMood,
            peakWindow = peakWindow,
            reasonThemes = reasonThemes,
            focusMinutes = focusMinutesToday,
            activeStreaks = streaks.count { it.isActive && it.currentCount > 0 }
        )

        val remedies = buildStrategies(
            todayScreenMins = todayScreenMins,
            totalSteps = totalSteps,
            unlockedCount = unlockedCount,
            unblockClearCount = unblockClearEvents.size,
            topChurnedApp = topChurnedApp,
            topMood = topMood,
            peakWindow = peakWindow,
            focusMinutes = focusMinutesToday,
            offlineNoteBlank = persistedTodayNote.isBlank()
        )

        return PersonalityAnalysisReport(
            date = today,
            isEndOfDayWindow = !nowTime.isBefore(LocalTime.of(20, 0)),
            disciplineScore = score,
            archetypeTitle = patternTitle,
            archetypeSummary = patternSummary,
            rankProgress = rankProgress,
            dailyXp = dailyXp,
            todayProgressLog = todayLog,
            dayHistory = mergedHistory,
            todayScreenTimeMinutes = todayScreenMins,
            sevenDayAvgMinutes = sevenDayAvgMins,
            todayTotalSteps = totalSteps,
            todayChallengeSteps = challengeSteps,
            blockedCountToday = blockedCountToday,
            unlockedCountToday = unlockedCount,
            resistedCountToday = resistedCount,
            resistanceRatePercent = resistanceRate,
            blockAdditionsToday = addEvents.size,
            unblockOrClearCountToday = unblockClearEvents.size,
            topChurnedApp = topChurnedApp,
            focusMinutesToday = focusMinutesToday,
            topMood = topMood,
            moodBreakdown = moodCounts,
            peakTemptationWindow = peakWindow,
            topReasonThemes = reasonThemes,
            observations = observations,
            remedies = remedies,
            hasEnoughData = hasData
        )
    }

    private fun computeDailyMomentumScore(
        screenMinutes: Int,
        blockedCount: Int,
        unlockedCount: Int,
        resistedCount: Int,
        unblockClearCount: Int,
        totalSteps: Int,
        focusMinutes: Int,
        moodCounts: Map<JournalMood, Int>,
        hasData: Boolean
    ): Int {
        if (!hasData) return 75

        var score = 70
        score += (resistedCount * 4).coerceAtMost(20)
        score -= (unlockedCount * 4).coerceAtMost(28)
        score -= (unblockClearCount * 7).coerceAtMost(28)
        score += (totalSteps / 1500).coerceAtMost(8)
        score += (focusMinutes / 15).coerceAtMost(12)

        val intentional = moodCounts[JournalMood.INTENTIONAL] ?: 0
        val impulsive = (moodCounts[JournalMood.BORED] ?: 0) +
            (moodCounts[JournalMood.HABIT] ?: 0) +
            (moodCounts[JournalMood.PROCRASTINATING] ?: 0)
        score += (intentional * 2).coerceAtMost(6)
        score -= (impulsive * 2).coerceAtMost(10)

        if (screenMinutes > 180) {
            score -= ((screenMinutes - 180) / 30 * 3).coerceAtMost(18)
        } else if (screenMinutes in 1..120 && blockedCount > 0) {
            score += 4
        }
        return score.coerceIn(10, 100)
    }

    private fun summarizeDailyPattern(
        score: Int,
        topMood: JournalMood?,
        unblockCount: Int,
        unlockedCount: Int,
        resistedCount: Int,
        screenMinutes: Int,
        peakWindow: String,
        hasData: Boolean
    ): Pair<String, String> {
        if (!hasData) {
            return "Fresh Day" to "Daily metrics, steps, focus blocks, and completed quests persist day by day to grow your rank."
        }
        if (unblockCount >= 3) {
            return "High Rule Turnover" to "Rules were toggled off or removed $unblockCount times today. Locking top distractions with a timer reduces repeat decisions."
        }
        if (peakWindow.contains("Late Night") && unlockedCount >= 2) {
            return "Late-Hour Checks" to "Most unlock prompts occurred after 22:00 when tiredness makes automatic phone checks harder to catch."
        }
        if (resistedCount >= unlockedCount && score >= 75) {
            return "Consistent Boundaries" to "Most friction pauses ended in closing the distraction instead of overriding your rules."
        }
        return when (topMood) {
            JournalMood.BORED -> "Boredom Checks" to "Most unlock notes cited boredom or filler time rather than a specific utility task."
            JournalMood.STRESSED, JournalMood.LONELY -> "Unwind Seeking" to "Unlocks clustered around stressful or tiring moments looking for a quick break."
            JournalMood.PROCRASTINATING -> "Pre-Task Detours" to "Unlock checks appeared right before starting focused work or study."
            JournalMood.HABIT -> "Muscle-Memory Opens" to "Repeated automatic taps opened apps even without a planned goal."
            JournalMood.INTENTIONAL -> if (screenMinutes > 240) {
                "Extended Sessions" to "Unlocks started intentionally, though total time stayed higher than planned."
            } else {
                "Deliberate Use" to "Unlocks carried clear stated reasons and stayed within controlled bounds."
            }
            null -> if (score >= 70) {
                "Steady Rhythm" to "Solid boundaries today with low rule churn."
            } else {
                "Elevated Screen Load" to "Higher screen usage or multiple overrides logged today; try a focus block or offline quest."
            }
        }
    }

    private fun computePeakWindow(timestamps: List<Instant>, zone: ZoneId): String {
        if (timestamps.isEmpty()) return "Not enough unlock events yet"
        val buckets = IntArray(4)
        timestamps.forEach { ts ->
            val hr = ts.atZone(zone).hour
            when (hr) {
                in 5..11 -> buckets[0]++
                in 12..16 -> buckets[1]++
                in 17..21 -> buckets[2]++
                else -> buckets[3]++
            }
        }
        val maxIdx = buckets.indices.maxByOrNull { buckets[it] } ?: 2
        return when (maxIdx) {
            0 -> "Morning (05:00 - 12:00)"
            1 -> "Afternoon (12:00 - 17:00)"
            2 -> "Evening (17:00 - 22:00)"
            else -> "Late Night (22:00 - 05:00)"
        }
    }

    private fun clusterReasons(reasons: List<String>): List<ReasonThemeSummary> {
        if (reasons.isEmpty()) return emptyList()
        val buckets = linkedMapOf<String, MutableList<String>>()
        for (raw in reasons) {
            val clean = raw.trim()
            if (clean.isBlank()) continue
            val lower = clean.lowercase()
            val category = when {
                listOf("dm", "message", "reply", "friend", "chat", "text", "call", "mom", "dad").any { it in lower } ->
                    "Social & Messaging"
                listOf("study", "work", "lecture", "class", "code", "project", "assignment", "learn", "tutorial").any { it in lower } ->
                    "Study / Work Claimed"
                listOf("bore", "timepass", "nothing", "scroll", "habit", "mindless", "chill").any { it in lower } ->
                    "Boredom / Autopilot"
                listOf("stress", "tired", "anx", "sad", "lonely", "break", "relax", "rest").any { it in lower } ->
                    "Rest / Break Seeking"
                else -> "General Curiosity"
            }
            buckets.getOrPut(category) { mutableListOf() }.add(clean)
        }
        return buckets.entries
            .sortedByDescending { it.value.size }
            .map { (theme, items) ->
                ReasonThemeSummary(
                    theme = theme,
                    count = items.size,
                    sampleNote = items.firstOrNull().orEmpty()
                )
            }
    }

    private fun buildObservations(
        todayScreenMins: Int,
        sevenDayAvgMins: Int,
        totalSteps: Int,
        challengeSteps: Int,
        unlockedCount: Int,
        resistedCount: Int,
        resistanceRate: Int,
        addCount: Int,
        unblockClearCount: Int,
        topChurnedApp: String?,
        topMood: JournalMood?,
        peakWindow: String,
        reasonThemes: List<ReasonThemeSummary>,
        focusMinutes: Int,
        activeStreaks: Int
    ): List<BehaviorObservation> = buildList {
        if (unblockClearCount >= 2) {
            add(
                BehaviorObservation(
                    title = "Rule Unblocking & Removal Turnover ($unblockClearCount times today)",
                    detail = "You disabled or removed shields $unblockClearCount times (vs $addCount added)" +
                        (topChurnedApp?.let { ", centered around $it" } ?: "") +
                        ".",
                    isWarning = true
                )
            )
        } else if (addCount > 0 && unblockClearCount == 0) {
            add(
                BehaviorObservation(
                    title = "Boundaries Held Intact",
                    detail = "You kept all rules intact today while strengthening $addCount rule(s).",
                    isWarning = false
                )
            )
        }

        if (unlockedCount + resistedCount > 0) {
            add(
                BehaviorObservation(
                    title = "Impulse Control Ratio: $resistanceRate% Resisted",
                    detail = "Closed distractions at the wall $resistedCount time(s) vs $unlockedCount unlock(s). Peak check window: $peakWindow.",
                    isWarning = resistanceRate < 45
                )
            )
        }

        if (topMood != null || reasonThemes.isNotEmpty()) {
            val moodText = topMood?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Mixed"
            val reasonText = reasonThemes.firstOrNull()?.let { "${it.theme} (${it.count}x)" } ?: "unlogged"
            add(
                BehaviorObservation(
                    title = "Most Logged Unlock Context: $moodText",
                    detail = "Top stated reason theme: $reasonText.",
                    isWarning = topMood in setOf(JournalMood.BORED, JournalMood.PROCRASTINATING, JournalMood.HABIT)
                )
            )
        }

        if (todayScreenMins > 0) {
            val delta = todayScreenMins - sevenDayAvgMins
            val cmp = if (sevenDayAvgMins > 0) {
                when {
                    delta > 20 -> "${delta}m above your 7-day average (${sevenDayAvgMins}m)"
                    delta < -20 -> "${-delta}m below your 7-day average (${sevenDayAvgMins}m)"
                    else -> "near your 7-day average (${sevenDayAvgMins}m)"
                }
            } else {
                "tracked today"
            }
            add(
                BehaviorObservation(
                    title = "Screen Load: ${todayScreenMins / 60}h ${todayScreenMins % 60}m",
                    detail = "Total screen time is $cmp, paired with ${focusMinutes}m of completed focus sessions.",
                    isWarning = todayScreenMins > 240
                )
            )
        }

        if (totalSteps > 0 || challengeSteps > 0) {
            add(
                BehaviorObservation(
                    title = "Movement & Step Friction: $totalSteps steps",
                    detail = if (challengeSteps > 0) "$totalSteps daily steps logged including $challengeSteps challenge steps walked before unlocking."
                    else "$totalSteps daily steps synced on-device.",
                    isWarning = totalSteps < 2000 && todayScreenMins > 180
                )
            )
        }

        if (activeStreaks > 0) {
            add(
                BehaviorObservation(
                    title = "Habit Continuity: $activeStreaks Active Streak(s)",
                    detail = "Showing up consistently builds durable offline routines.",
                    isWarning = false
                )
            )
        }
    }

    private fun buildStrategies(
        todayScreenMins: Int,
        totalSteps: Int,
        unlockedCount: Int,
        unblockClearCount: Int,
        topChurnedApp: String?,
        topMood: JournalMood?,
        peakWindow: String,
        focusMinutes: Int,
        offlineNoteBlank: Boolean
    ): List<HabitRemedy> = buildList {
        if (offlineNoteBlank) {
            add(
                HabitRemedy(
                    title = "Claim Today's Offline Quest (+10 XP)",
                    reason = "Real growth happens off-screen: reading, training, cooking, or talking face to face.",
                    actionStep = "Step away from the phone for 20 minutes to finish one offline activity, then log it above.",
                    category = RemedyCategory.OFFLINE
                )
            )
        }

        if (unblockClearCount >= 2) {
            add(
                HabitRemedy(
                    title = "Reduce Decision Fatigue with Nuclear Lock",
                    reason = "Toggling rules $unblockClearCount times today${topChurnedApp?.let { " on $it" } ?: ""} drains attention.",
                    actionStep = "Lock your #1 distracting app with a timed Nuclear Lock or Strict Schedule before $peakWindow.",
                    category = RemedyCategory.LOCK
                )
            )
        }

        if (topMood == JournalMood.BORED || topMood == JournalMood.HABIT || (totalSteps < 3000 && unlockedCount >= 2)) {
            add(
                HabitRemedy(
                    title = "Swap Hold Friction for Walk 30+ Steps",
                    reason = "Moving physically interrupts automatic opening routines far better than a passive countdown.",
                    actionStep = "Edit your top distraction app in Shields and set Unlock Challenge -> Walk 30-50 steps.",
                    category = RemedyCategory.MOVEMENT
                )
            )
        }

        if (topMood == JournalMood.PROCRASTINATING || focusMinutes == 0) {
            add(
                HabitRemedy(
                    title = "Start with a 10-Minute Focus Timer",
                    reason = "Starting a tiny focus timer removes the friction of staring at a large task.",
                    actionStep = "Open Focus tab, select a 10-minute preset, and keep the distracting apps locked.",
                    category = RemedyCategory.FRICTION
                )
            )
        }

        if (topMood == JournalMood.STRESSED || topMood == JournalMood.LONELY) {
            add(
                HabitRemedy(
                    title = "Take a Real Off-Screen Break",
                    reason = "Fast feeds rarely give the rest you wanted when feeling tired or stressed.",
                    actionStep = "Drink a glass of water, stretch for 2 minutes, or step outside without carrying your phone.",
                    category = RemedyCategory.OFFLINE
                )
            )
        }

        if (peakWindow.contains("Late Night")) {
            add(
                HabitRemedy(
                    title = "Protect Sleep Hours with Bedtime Guardian",
                    reason = "Recent unlock attempts clustered late at night when fatigue makes healthy limits harder to hold.",
                    actionStep = "Enable Bedtime Guardian (22:30 - 06:30) in Settings and charge the phone away from the bed.",
                    category = RemedyCategory.SCHEDULE
                )
            )
        }

        if (todayScreenMins > 210 && size < 4) {
            add(
                HabitRemedy(
                    title = "Pair App Shields with a Daily Time Budget",
                    reason = "Repeated brief unlocks can still add up across a day (${todayScreenMins}m today).",
                    actionStep = "Set a Daily Time Budget (30-45m) paired with a Math challenge on repeat apps in Shields.",
                    category = RemedyCategory.FRICTION
                )
            )
        }

        if (isEmpty()) {
            add(
                HabitRemedy(
                    title = "Keep Morning Hours Screen-Light",
                    reason = "Starting the day off-screen leaves more focus for work, study, and physical energy.",
                    actionStep = "Try an automated Morning Focus schedule (06:30 - 09:00) on your top distraction rules.",
                    category = RemedyCategory.SCHEDULE
                )
            )
        }
    }
}
