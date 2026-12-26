package com.focusforge.domain.analytics

import com.focusforge.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Only the time and decision are needed. Never load a journal or an app label to repair XP.
data class LedgerChoice(val timestamp: Instant, val eventType: BehaviorEventType)

/** Build replacement rows, never additive XP adjustments. Safe to replay after process death. */
internal fun reconcileDays(
    through: LocalDate, zone: ZoneId, history: List<DailyProgressLog>, choices: List<LedgerChoice>,
    sessions: List<FocusSession>, steps: List<DailyStepLog>, from: LocalDate = LocalDate.MIN
): List<DailyProgressLog> {
    val old = history.associateBy { it.date }
    val decisions = choices.filter { it.eventType == BehaviorEventType.URGE_RESISTED ||
        it.eventType == BehaviorEventType.APP_UNLOCKED }.groupBy { it.timestamp.atZone(zone).toLocalDate() }
    val finished = sessions.filter { it.status == SessionStatus.COMPLETED && it.completedMinutes > 0 }
        .groupBy { it.startedAt.atZone(zone).toLocalDate() }
    val walked = steps.associateBy { it.date }
    val dates = (old.keys + decisions.keys + finished.keys + walked.keys).filter { it <= through }.sorted()
    var lifetime = 0
    var previousFocus: LocalDate? = null
    val minutes = mutableMapOf<LocalDate, Int>()
    val changed = mutableListOf<DailyProgressLog>()
    for (date in dates) {
        val previous = old[date] ?: DailyProgressLog(date)
        val saved = finished[date].orEmpty()
        val focus = maxOf(previous.focusMinutes, saved.sumOf { it.completedMinutes })
        minutes[date] = focus
        val comeback = previousFocus?.let { it <= date.minusDays(3) } == true
        if (focus > 0) previousFocus = date
        if (date < from) {
            lifetime += previous.totalXpEarnedToday
            continue
        }
        val rows = decisions[date].orEmpty()
        val exits = rows.filter { it.eventType == BehaviorEventType.URGE_RESISTED }
        val resisted = maxOf(previous.resistedCount, exits.size)
        val passes = maxOf(previous.unlockedCount, rows.size - exits.size)
        val stepCount = maxOf(previous.steps, walked[date]?.totalSteps ?: 0, walked[date]?.challengeSteps ?: 0)
        val returned = saved.any { session ->
            session.completedMinutes >= 5 && exits.any { event ->
                session.startedAt >= event.timestamp && session.startedAt <= event.timestamp.plusSeconds(900)
            }
        }
        val calculated = RankSystem.calculateDailyXp(
            steps = stepCount, screenMinutes = previous.screenMinutes, resistedCount = resisted,
            unlockedCount = passes, clearedRulesCount = 0, activeRulesCount = 0, focusMinutes = focus,
            offlineQuestNote = previous.offlineQuestNote,
            priorFocusDays = (1L..6L).count { (minutes[date.minusDays(it)] ?: 0) >= 10 },
            returnedToFocus = returned, resumedAfterBreak = comeback,
            planKept = RankSystem.QUEST_PLAN in previous.completedQuestIds,
            priorKeptDays = (1L..6L).count {
                RankSystem.QUEST_PLAN in old[date.minusDays(it)]?.completedQuestIds.orEmpty()
            }
        )
        val xp = RankSystem.preserveEarned(calculated, previous.totalXpEarnedToday)
        lifetime += xp.totalXp
        val update = previous.copy(
            totalXpEarnedToday = xp.totalXp,
            baseXp = if (xp.totalXp > previous.totalXpEarnedToday) xp.baseXp else previous.baseXp,
            questXp = if (xp.totalXp > previous.totalXpEarnedToday) xp.questXp else previous.questXp,
            completedQuestIds = (previous.completedQuestIds + xp.completedQuestIds).distinct(),
            rankTitleAtEnd = RankSystem.rankForXp(lifetime).currentRank.title,
            steps = stepCount, focusMinutes = focus, resistedCount = resisted, unlockedCount = passes
        )
        if (update != previous || (date !in old && (passes > 0 || focus > 0 || stepCount > 0 || resisted > 0))) {
            changed += update
        }
    }
    return changed
}
