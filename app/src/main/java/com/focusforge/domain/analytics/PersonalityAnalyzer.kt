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
    MINDFULNESS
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
 * Pure Kotlin offline behavioral analyzer. Synthesizes daily screen time, steps,
 * unlock reasons & moods, urge resistance vs give-in ratio, and rule churn
 * (how often rules were blocked/unblocked/cleared) into actionable personality insights.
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
        streaks: List<Streak>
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

        // Mood aggregation across journals and unlock events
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

        // Rule churn / most frequently unlocked or cleared app
        val churnByApp = (addEvents + unblockClearEvents).groupingBy { it.appName }.eachCount()
        val topChurnedApp = churnByApp.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key

        // Time-of-day temptation window (across today's unlocks + recent 7 days if today is sparse)
        val temptationTimestamps = buildList {
            addAll(todayJournals.map { it.timestamp })
            addAll(unlockEvents.map { it.timestamp })
            if (isEmpty()) {
                addAll(journalEntries.take(20).map { it.timestamp })
            }
        }
        val peakWindow = computePeakWindow(temptationTimestamps, zone)

        // Reason keyword clustering
        val reasonTexts = buildList {
            todayJournals.forEach { add(it.reason) }
            unlockEvents.filter { it.detail.isNotBlank() }.forEach { add(it.detail) }
        }
        val reasonThemes = clusterReasons(reasonTexts)

        val hasData = todayScreenMins > 0 || blockedCountToday > 0 || unlockedCount > 0 ||
            resistedCount > 0 || totalSteps > 0 || unblockClearEvents.isNotEmpty() || focusMinutesToday > 0

        // Discipline score (0-100)
        val score = computeDisciplineScore(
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

        val (archetypeTitle, archetypeSummary) = classifyArchetype(
            score = score,
            topMood = topMood,
            unblockCount = unblockClearEvents.size,
            unlockedCount = unlockedCount,
            resistedCount = resistedCount,
            screenMinutes = todayScreenMins,
            peakWindow = peakWindow,
            hasData = hasData
        )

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

        val remedies = buildRemedies(
            todayScreenMins = todayScreenMins,
            totalSteps = totalSteps,
            unlockedCount = unlockedCount,
            unblockClearCount = unblockClearEvents.size,
            topChurnedApp = topChurnedApp,
            topMood = topMood,
            peakWindow = peakWindow,
            focusMinutes = focusMinutesToday
        )

        return PersonalityAnalysisReport(
            date = today,
            isEndOfDayWindow = !nowTime.isBefore(LocalTime.of(20, 0)),
            disciplineScore = score,
            archetypeTitle = archetypeTitle,
            archetypeSummary = archetypeSummary,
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

    private fun computeDisciplineScore(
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
        // Resistance rewards & unlock penalties
        score += (resistedCount * 4).coerceAtMost(20)
        score -= (unlockedCount * 4).coerceAtMost(28)
        // Rule-churn (deleting/disabling blocks repeatedly) shows willpower negotiation
        score -= (unblockClearCount * 7).coerceAtMost(28)
        // Movement & deep work boost
        score += (totalSteps / 1500).coerceAtMost(8)
        score += (focusMinutes / 15).coerceAtMost(12)
        // Intentional unlocks carry less penalty than habit/boredom/procrastination
        val intentional = moodCounts[JournalMood.INTENTIONAL] ?: 0
        val impulsive = (moodCounts[JournalMood.BORED] ?: 0) +
            (moodCounts[JournalMood.HABIT] ?: 0) +
            (moodCounts[JournalMood.PROCRASTINATING] ?: 0)
        score += (intentional * 2).coerceAtMost(6)
        score -= (impulsive * 2).coerceAtMost(10)
        // Heavy screen time (> 3h) gradually lowers score
        if (screenMinutes > 180) {
            score -= ((screenMinutes - 180) / 30 * 3).coerceAtMost(18)
        } else if (screenMinutes in 1..120 && blockedCount > 0) {
            score += 4
        }
        return score.coerceIn(10, 100)
    }

    private fun classifyArchetype(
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
            return "Fresh Slate" to "Use FocusForge today to build blocks, log your unlock reasons, and walk steps. Your behavioral profile adapts automatically."
        }
        if (unblockCount >= 3) {
            return "Rule Negotiator" to "You toggled off or deleted rules multiple times today. The friction wall stopped the initial impulse, but later negotiation undid the barrier."
        }
        if (peakWindow.contains("Late Night") && unlockedCount >= 2) {
            return "Nighttime Drifter" to "Mental fatigue after 10 PM is lowering your guard, leading to late-night unlocks when executive control is depleted."
        }
        if (resistedCount >= unlockedCount && score >= 75) {
            return "Intentional Builder" to "Strong self-regulation today: you paused at friction gates, kept rules intact, and controlled screen impulses."
        }
        return when (topMood) {
            JournalMood.BORED -> "Stimulation Seeker" to "Most unlock checks stem from boredom rather than real utility. Your brain is hunting fast novelty hits."
            JournalMood.STRESSED, JournalMood.LONELY -> "Stress Escapist" to "Apps are acting as a numbing valve for stress or discomfort instead of real recovery."
            JournalMood.PROCRASTINATING -> "Friction Avoider" to "Opening distracting apps correlates with avoiding a demanding task right before starting."
            JournalMood.HABIT -> "Autopilot Tapper" to "Muscle memory opens apps before conscious choice kicks in."
            JournalMood.INTENTIONAL -> if (screenMinutes > 240) {
                "Over-Committed Surfer" to "Even with intentional starts, sessions are expanding past planned boundaries."
            } else {
                "Mindful Operator" to "When you unlocked blocked apps, you stated clear intentions and kept urges contained."
            }
            null -> if (score >= 70) {
                "Disciplined Protector" to "Solid boundaries today with low override churn."
            } else {
                "Distraction-Prone Pattern" to "High screen load or overrides detected today. Stronger friction challenges will help rebuild focus."
            }
        }
    }

    private fun computePeakWindow(timestamps: List<Instant>, zone: ZoneId): String {
        if (timestamps.isEmpty()) return "Not enough unlock events yet"
        val buckets = IntArray(4) // 0=Morning, 1=Afternoon, 2=Evening, 3=Late Night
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
                    "Stress Relief / Break"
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
                    title = "Rule Unblocking & Removal Churn ($unblockClearCount times today)",
                    detail = "You disabled or deleted blocks $unblockClearCount times (vs $addCount times added)" +
                        (topChurnedApp?.let { ", centered around $it" } ?: "") +
                        ". Removing shields mid-day signals willpower negotiation.",
                    isWarning = true
                )
            )
        } else if (addCount > 0 && unblockClearCount == 0) {
            add(
                BehaviorObservation(
                    title = "Boundaries Held Firm",
                    detail = "You strengthened $addCount shield rule(s) today and cleared zero rules under impulse.",
                    isWarning = false
                )
            )
        }

        if (unlockedCount + resistedCount > 0) {
            add(
                BehaviorObservation(
                    title = "Impulse Control Ratio: $resistanceRate% Resisted",
                    detail = "Stopped at the wall $resistedCount time(s) and completed unlocks $unlockedCount time(s). Peak craving window: $peakWindow.",
                    isWarning = resistanceRate < 45
                )
            )
        }

        if (topMood != null || reasonThemes.isNotEmpty()) {
            val moodText = topMood?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Mixed"
            val reasonText = reasonThemes.firstOrNull()?.let { "${it.theme} (${it.count}x)" } ?: "unlogged"
            add(
                BehaviorObservation(
                    title = "Primary Trigger: $moodText",
                    detail = "Most frequent stated unlock intent: $reasonText.",
                    isWarning = topMood in setOf(JournalMood.BORED, JournalMood.PROCRASTINATING, JournalMood.HABIT)
                )
            )
        }

        if (todayScreenMins > 0) {
            val delta = todayScreenMins - sevenDayAvgMins
            val cmp = if (sevenDayAvgMins > 0) {
                if (delta > 20) "${delta}m above your 7-day average (${sevenDayAvgMins}m)"
                else if (delta < -20) "${-delta}m below your 7-day average (${sevenDayAvgMins}m)"
                else "near your 7-day average (${sevenDayAvgMins}m)"
            } else {
                "tracked today"
            }
            add(
                BehaviorObservation(
                    title = "Screen Load: ${todayScreenMins / 60}h ${todayScreenMins % 60}m",
                    detail = "Your total usage is $cmp, paired with ${focusMinutes}m of structured focus timer sessions.",
                    isWarning = todayScreenMins > 240
                )
            )
        }

        if (totalSteps > 0 || challengeSteps > 0) {
            add(
                BehaviorObservation(
                    title = "Movement & Step Friction: $totalSteps steps",
                    detail = if (challengeSteps > 0) "$totalSteps daily steps logged including $challengeSteps challenge steps walked before unlocking."
                    else "$totalSteps daily steps tracked locally.",
                    isWarning = totalSteps < 2000 && todayScreenMins > 180
                )
            )
        }

        if (activeStreaks > 0) {
            add(
                BehaviorObservation(
                    title = "Momentum: $activeStreaks Active Streak(s)",
                    detail = "Keeping active streaks protects long-term identity change beyond single-day slip-ups.",
                    isWarning = false
                )
            )
        }
    }

    private fun buildRemedies(
        todayScreenMins: Int,
        totalSteps: Int,
        unlockedCount: Int,
        unblockClearCount: Int,
        topChurnedApp: String?,
        topMood: JournalMood?,
        peakWindow: String,
        focusMinutes: Int
    ): List<HabitRemedy> = buildList {
        if (unblockClearCount >= 2) {
            add(
                HabitRemedy(
                    title = "Stop Mid-Day Rule Bargaining with Nuclear Lock",
                    reason = "You disabled or deleted blocks $unblockClearCount times today${topChurnedApp?.let { " on $it" } ?: ""}.",
                    actionStep = "Lock your #1 culprit app with a 2h-4h Nuclear Lock or Strict Schedule before $peakWindow so toggling off isn't an option.",
                    category = RemedyCategory.LOCK
                )
            )
        }

        if (topMood == JournalMood.BORED || topMood == JournalMood.HABIT || (totalSteps < 3000 && unlockedCount >= 2)) {
            add(
                HabitRemedy(
                    title = "Switch Easy Hold Walls to Walk 30+ Steps Challenge",
                    reason = "Boredom and autopilot scrolling collapse instantly once physical movement interrupts the dopamine loop.",
                    actionStep = "Edit your top distraction app in Shields and set Challenge -> Walk 30-50 steps.",
                    category = RemedyCategory.MOVEMENT
                )
            )
        }

        if (topMood == JournalMood.PROCRASTINATING || focusMinutes == 0) {
            add(
                HabitRemedy(
                    title = "Run a 10-Minute Low-Stakes Focus Block First",
                    reason = "Task-avoidance triggers craving spikes right before starting uncomfortable work.",
                    actionStep = "Open Focus tab -> pick 10m Timer + Brown Noise -> start before touching any feed.",
                    category = RemedyCategory.FRICTION
                )
            )
        }

        if (topMood == JournalMood.STRESSED || topMood == JournalMood.LONELY) {
            add(
                HabitRemedy(
                    title = "Replace Screen Numbing with 2-Minute Physiological Reset",
                    reason = "Social feeds temporarily spike cortisol/comparison after stress, leaving you more drained.",
                    actionStep = "Tap Panic Rescue in Streaks for a 3-cycle 4-4-4 breath + drink cold water before unlocking.",
                    category = RemedyCategory.MINDFULNESS
                )
            )
        }

        if (peakWindow.contains("Late Night")) {
            add(
                HabitRemedy(
                    title = "Protect Sleep with Bedtime Guardian",
                    reason = "Your unlock attempts cluster in Late Night hours when tiredness eliminates restraint.",
                    actionStep = "Enable Bedtime Guardian (22:30 - 06:30) in Settings and put the phone across the room.",
                    category = RemedyCategory.SCHEDULE
                )
            )
        }

        if (todayScreenMins > 210 && size < 4) {
            add(
                HabitRemedy(
                    title = "Set a Hard Daily Time Budget (Instead of Only Hold Walls)",
                    reason = "Individual unlock challenges still add up to long cumulative sessions (${todayScreenMins}m today).",
                    actionStep = "Switch repeat offenders in Shields -> Block Mode -> Daily Time Budget (30-45m/day) paired with Multiplication Math.",
                    category = RemedyCategory.FRICTION
                )
            )
        }

        if (isEmpty()) {
            add(
                HabitRemedy(
                    title = "Keep Phone Out of Arm's Reach During First Hour Awake",
                    reason = "Morning dopamine cues set the baseline craving level for the entire rest of the day.",
                    actionStep = "Schedule strict morning focus hours (06:30 - 09:30) in your top distraction rules.",
                    category = RemedyCategory.SCHEDULE
                )
            )
        }
    }
}
