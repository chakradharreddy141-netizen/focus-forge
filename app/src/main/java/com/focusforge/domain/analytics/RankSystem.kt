package com.focusforge.domain.analytics

/**
 * 18-tier discipline progression system (Bronze 1 -> Spartan 3) with steeper
 * XP curves in upper ranks and optional daily quests for faster advancement.
 */
enum class DisciplineTierGroup {
    BRONZE,
    SILVER,
    GOLD,
    PLATINUM,
    DIAMOND,
    SPARTAN
}

data class DisciplineRank(
    val level: Int, // 1..18
    val title: String,
    val group: DisciplineTierGroup,
    val minTotalXp: Int
) {
    // Stored titles stay stable for old histories and exported archives.
    val chapter get() = listOf("First light", "Roots", "Grove", "Canopy", "Summit", "Aurora")[group.ordinal]
    val step get() = listOf("I", "II", "III")[(level - 1) % 3]
    val displayTitle get() = "$chapter $step"
}

data class RankProgress(
    val currentRank: DisciplineRank,
    val nextRank: DisciplineRank?,
    val totalXp: Int,
    val xpIntoCurrentRank: Int,
    val xpRequiredForNextRank: Int,
    val progressFraction: Float
)

data class DailyQuestStatus(
    val id: String,
    val title: String,
    val description: String,
    val rewardXp: Int,
    val isCompleted: Boolean,
    val progressLabel: String,
    val requiresManualClaim: Boolean = false
)

data class DailyXpBreakdown(
    val baseXp: Int,
    val questXp: Int,
    val totalXp: Int,
    val completedQuestIds: List<String>,
    val quests: List<DailyQuestStatus>
)

object RankSystem {

    const val QUEST_RHYTHM_WEEK = "three_focus_days"
    const val QUEST_STEADY = "five_practice_days"
    const val QUEST_COMEBACK = "restart_after_break"
    const val QUEST_PLAN = "kept_routine_v1"
    const val QUEST_WEEK = "routine_week_v1"
    const val QUEST_RETURN = "return_after_pause"

    const val QUEST_START = "focus_10"
    const val QUEST_RHYTHM = "focus_25"
    const val QUEST_DEEP_WORK = "deep_work"
    const val QUEST_BODY_OVER_SCROLL = "stride_goal"
    const val QUEST_OFFLINE_CRAFT = "offline_craft"

    /**
     * Progressively steeper thresholds:
     * Bronze (+120/+150), Silver (+200/+260/+320), Gold (+420/+520/+620),
     * Platinum (+800/+980/+1160), Diamond (+1500/+1800/+2100), Spartan (+2800/+3500/+4500).
     */
    val RANKS: List<DisciplineRank> = listOf(
        DisciplineRank(1, "Bronze 1", DisciplineTierGroup.BRONZE, 0),
        DisciplineRank(2, "Bronze 2", DisciplineTierGroup.BRONZE, 120),
        DisciplineRank(3, "Bronze 3", DisciplineTierGroup.BRONZE, 270),
        DisciplineRank(4, "Silver 1", DisciplineTierGroup.SILVER, 470),
        DisciplineRank(5, "Silver 2", DisciplineTierGroup.SILVER, 730),
        DisciplineRank(6, "Silver 3", DisciplineTierGroup.SILVER, 1050),
        DisciplineRank(7, "Gold 1", DisciplineTierGroup.GOLD, 1470),
        DisciplineRank(8, "Gold 2", DisciplineTierGroup.GOLD, 1990),
        DisciplineRank(9, "Gold 3", DisciplineTierGroup.GOLD, 2610),
        DisciplineRank(10, "Platinum 1", DisciplineTierGroup.PLATINUM, 3410),
        DisciplineRank(11, "Platinum 2", DisciplineTierGroup.PLATINUM, 4390),
        DisciplineRank(12, "Platinum 3", DisciplineTierGroup.PLATINUM, 5550),
        DisciplineRank(13, "Diamond 1", DisciplineTierGroup.DIAMOND, 7050),
        DisciplineRank(14, "Diamond 2", DisciplineTierGroup.DIAMOND, 8850),
        DisciplineRank(15, "Diamond 3", DisciplineTierGroup.DIAMOND, 10950),
        DisciplineRank(16, "Spartan 1", DisciplineTierGroup.SPARTAN, 13750),
        DisciplineRank(17, "Spartan 2", DisciplineTierGroup.SPARTAN, 17250),
        DisciplineRank(18, "Spartan 3", DisciplineTierGroup.SPARTAN, 21750)
    )

    fun rankForXp(totalXp: Int): RankProgress {
        val clampedXp = totalXp.coerceAtLeast(0)
        val currentIdx = RANKS.indexOfLast { clampedXp >= it.minTotalXp }.coerceAtLeast(0)
        val current = RANKS[currentIdx]
        val next = RANKS.getOrNull(currentIdx + 1)

        if (next == null) {
            return RankProgress(
                currentRank = current,
                nextRank = null,
                totalXp = clampedXp,
                xpIntoCurrentRank = clampedXp - current.minTotalXp,
                xpRequiredForNextRank = 0,
                progressFraction = 1f
            )
        }

        val span = (next.minTotalXp - current.minTotalXp).coerceAtLeast(1)
        val into = (clampedXp - current.minTotalXp).coerceAtLeast(0)
        return RankProgress(
            currentRank = current,
            nextRank = next,
            totalXp = clampedXp,
            xpIntoCurrentRank = into,
            xpRequiredForNextRank = span,
            progressFraction = (into.toFloat() / span.toFloat()).coerceIn(0f, 1f)
        )
    }

    fun nextFocusGoal(minutes: Int): Int? = listOf(10, 25, 45).firstOrNull { it > minutes }

    // A day is counted once, even after edits or a change in scoring rules.
    fun preserveEarned(current: DailyXpBreakdown, previous: Int): DailyXpBreakdown {
        val retained = (previous - current.totalXp).coerceAtLeast(0)
        return current.copy(baseXp = current.baseXp + retained, totalXp = current.totalXp + retained)
    }

    fun calculateDailyXp(
        steps: Int,
        screenMinutes: Int,
        resistedCount: Int,
        unlockedCount: Int,
        clearedRulesCount: Int,
        activeRulesCount: Int,
        focusMinutes: Int,
        offlineQuestNote: String,
        priorFocusDays: Int = 0,
        returnedToFocus: Boolean = false,
        resumedAfterBreak: Boolean = false,
        planKept: Boolean = false,
        priorKeptDays: Int = 0
    ): DailyXpBreakdown {
        // No points for opening the phone, accumulating triggers or merely saving a rule.
        val focus = focusMinutes.coerceAtLeast(0)
        val baseXp = focus.coerceAtMost(120) + (steps.coerceIn(0, 12000) / 1000) * 4 +
            if (!planKept && resistedCount > 0) 10 else 0
        val startDone = focus >= 10
        val rhythmDone = focus >= 25
        val deepWorkDone = focusMinutes >= 45
        val strideGoalDone = steps >= 6000
        val offlineDone = offlineQuestNote.isNotBlank()

        val quests = listOf(
            DailyQuestStatus(
                id = QUEST_PLAN, title = "Kept your plan",
                description = "Check in on Week. Includes any points for leaving an app.",
                rewardXp = 20, isCompleted = planKept,
                progressLabel = if (planKept) "Self-reported" else "Today or yesterday"
            ),
            DailyQuestStatus(
                id = QUEST_WEEK, title = "Your weekly rhythm",
                description = "Keep your plan today and on four of the previous six days",
                rewardXp = 15, isCompleted = planKept && priorKeptDays >= 4,
                progressLabel = "${(priorKeptDays.coerceIn(0, 4) + if (planKept) 1 else 0)}/5 days"
            ),
            DailyQuestStatus(
                id = QUEST_START,
                title = "Make a start",
                description = "Finish 10 focused minutes",
                rewardXp = 20,
                isCompleted = startDone,
                progressLabel = "${focus.coerceAtMost(10)}/10 min"
            ),
            DailyQuestStatus(
                id = QUEST_RHYTHM,
                title = "Find your rhythm",
                description = "Build up to 25 minutes across sessions",
                rewardXp = 35,
                isCompleted = rhythmDone,
                progressLabel = "${focus.coerceAtMost(25)}/25 min"
            ),
            DailyQuestStatus(
                id = QUEST_DEEP_WORK,
                title = "Deep work",
                description = "Complete 45+ minutes in Focus Timer sessions today",
                rewardXp = 55,
                isCompleted = deepWorkDone,
                progressLabel = "${focusMinutes.coerceAtMost(45)}/45 min"
            ),
            DailyQuestStatus(
                id = QUEST_RHYTHM_WEEK,
                title = "Three days in seven",
                description = "Reach 10 minutes today and on two other days in the last week",
                rewardXp = 15,
                isCompleted = startDone && priorFocusDays >= 2,
                progressLabel = "${priorFocusDays.coerceIn(0, 2) + (if (startDone) 1 else 0)}/3 days"
            ),
            DailyQuestStatus(
                id = QUEST_RETURN,
                title = "Back to focus",
                description = "Start within 15 minutes of leaving a blocked app and finish at least 5 minutes",
                rewardXp = 10,
                isCompleted = returnedToFocus,
                progressLabel = if (returnedToFocus) "Earned today" else "Once per day"
            ),
            DailyQuestStatus(
                id = QUEST_STEADY,
                title = "Steady practice",
                description = "Ten minutes today and on four other days in the past week",
                rewardXp = 15,
                isCompleted = startDone && priorFocusDays >= 4,
                progressLabel = "${priorFocusDays.coerceIn(0, 4) + (if (startDone) 1 else 0)}/5 days"
            ),
            DailyQuestStatus(
                id = QUEST_COMEBACK,
                title = "A fresh start",
                description = "Complete five minutes after two or more full days away",
                rewardXp = 10,
                isCompleted = focus >= 5 && resumedAfterBreak,
                progressLabel = if (focus >= 5 && resumedAfterBreak) "Welcome back" else "No streak required"
            ),
            DailyQuestStatus(
                id = QUEST_BODY_OVER_SCROLL,
                title = "Take a walk",
                description = "Reach 6,000 steps if tracking is on",
                rewardXp = 40,
                isCompleted = strideGoalDone,
                progressLabel = "${steps.coerceAtMost(6000)}/6,000 steps"
            ),
            DailyQuestStatus(
                id = QUEST_OFFLINE_CRAFT,
                title = "Time offline",
                description = "Log one meaningful offline action today (book, sport, craft, walk)",
                rewardXp = 10,
                isCompleted = offlineDone,
                progressLabel = if (offlineDone) "Logged" else "Tap to log offline win",
                requiresManualClaim = true
            )
        )

        val completedIds = quests.filter { it.isCompleted }.map { it.id }
        val questXp = quests.filter { it.isCompleted }.sumOf { it.rewardXp }
        return DailyXpBreakdown(
            baseXp = baseXp,
            questXp = questXp,
            totalXp = baseXp + questXp,
            completedQuestIds = completedIds,
            quests = quests
        )
    }
}
