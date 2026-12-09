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
)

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

    const val QUEST_HOLD_THE_LINE = "iron_walls"
    const val QUEST_URGE_CIRCUIT = "urge_master"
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

    fun calculateDailyXp(
        steps: Int,
        screenMinutes: Int,
        resistedCount: Int,
        unlockedCount: Int,
        clearedRulesCount: Int,
        activeRulesCount: Int,
        focusMinutes: Int,
        offlineQuestNote: String
    ): DailyXpBreakdown {
        val urgeXp = (resistedCount.coerceAtLeast(0) * 18).coerceAtMost(120)
        val focusXp = ((focusMinutes.coerceAtLeast(0) / 10) * 8).coerceAtMost(120)
        val movementXp = ((steps.coerceAtLeast(0) / 1000) * 6).coerceAtMost(72)
        val restraintXp = when {
            screenMinutes <= 0 -> 0
            screenMinutes <= 180 -> 35
            screenMinutes <= 240 -> 20
            screenMinutes <= 300 -> 10
            else -> 0
        }
        val presenceXp = if (steps > 0 || resistedCount > 0 || focusMinutes > 0 || screenMinutes > 0) 15 else 0
        val baseXp = urgeXp + focusXp + movementXp + restraintXp + presenceXp

        val holdLineDone = activeRulesCount > 0 && clearedRulesCount == 0 && unlockedCount <= 1
        val urgeMasterDone = resistedCount >= 3
        val deepWorkDone = focusMinutes >= 45
        val strideGoalDone = steps >= 6000
        val offlineDone = offlineQuestNote.isNotBlank()

        val quests = listOf(
            DailyQuestStatus(
                id = QUEST_HOLD_THE_LINE,
                title = "Hold the Line",
                description = "Keep your active shields intact (0 cleared rules, <= 1 unlock today)",
                rewardXp = 50,
                isCompleted = holdLineDone,
                progressLabel = if (holdLineDone) "Complete" else "$clearedRulesCount cleared / $unlockedCount unlocks"
            ),
            DailyQuestStatus(
                id = QUEST_URGE_CIRCUIT,
                title = "Urge Circuit Breaker",
                description = "Resist at least 3 distracted app/site triggers today",
                rewardXp = 45,
                isCompleted = urgeMasterDone,
                progressLabel = "${resistedCount.coerceAtMost(3)}/3 resisted"
            ),
            DailyQuestStatus(
                id = QUEST_DEEP_WORK,
                title = "Deep Work Block",
                description = "Complete 45+ minutes in Focus Timer sessions today",
                rewardXp = 55,
                isCompleted = deepWorkDone,
                progressLabel = "${focusMinutes.coerceAtMost(45)}/45 min"
            ),
            DailyQuestStatus(
                id = QUEST_BODY_OVER_SCROLL,
                title = "Body Over Scroll",
                description = "Walk 6,000+ steps instead of mindless scrolling",
                rewardXp = 40,
                isCompleted = strideGoalDone,
                progressLabel = "${steps.coerceAtMost(6000)}/6,000 steps"
            ),
            DailyQuestStatus(
                id = QUEST_OFFLINE_CRAFT,
                title = "Real-World Offline Quest",
                description = "Log one meaningful offline action today (book, sport, craft, walk)",
                rewardXp = 60,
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
