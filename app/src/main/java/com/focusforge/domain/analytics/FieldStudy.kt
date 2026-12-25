package com.focusforge.domain.analytics

import com.focusforge.domain.model.*
import java.time.*

/** The denominator is always the number of responses, never days since install. */
data class DailyCheck(val day: LocalDate, val minutes: Int, val interrupted: Boolean,
                      val worked: Boolean?, val followed: Boolean)
data class CheckSummary(val days: Int, val typicalMinutes: Int?, val interruptions: Int,
                        val worked: Int, val observed: Int, val followed: Int)

fun summarizeChecks(checks: List<DailyCheck>, first: LocalDate, last: LocalDate): CheckSummary {
    val rows = checks.filter { it.day in first..last }.associateBy { it.day }.values
    val values = rows.map { it.minutes }.sorted()
    val median = if (values.size < 3) null else
        (values[(values.size - 1) / 2] + values[values.size / 2]) / 2
    return CheckSummary(rows.size, median, rows.count { it.interrupted },
        rows.count { it.worked == true }, rows.count { it.worked != null }, rows.count { it.followed })
}

data class WindowResult(val passes: Int, val exits: Int, val automatic: Int, val observedDays: Int) {
    val choices get() = exits + passes
}

fun reviewWindow(plan: ChoicePlan, events: List<BehaviorEvent>, zone: ZoneId = ZoneId.systemDefault()): WindowResult {
    val rows = events.filter {
        it.eventType in setOf(BehaviorEventType.APP_UNLOCKED, BehaviorEventType.URGE_RESISTED,
            BehaviorEventType.AUTO_REDIRECT) && plan.applies(it.timestamp.atZone(zone).toLocalDateTime())
    }
    return WindowResult(rows.count { it.eventType == BehaviorEventType.APP_UNLOCKED },
        rows.count { it.eventType == BehaviorEventType.URGE_RESISTED },
        rows.count { it.eventType == BehaviorEventType.AUTO_REDIRECT },
        rows.map { it.timestamp.atZone(zone).toLocalDate() }.distinct().size)
}

fun holdSeconds(base: Int, repeated: Int, enabled: Boolean): Int =
    (base + if (enabled) (repeated - 1).coerceIn(0, 3) * 3 else 0).coerceIn(2, 120)

data class PracticeRecord(val sessions: Int, val days: Int, val longest: Int, val returns: Int,
                          val exits: Int, val passes: Int, val automatic: Int, val minutes: Int)

fun practiceRecord(day: LocalDate, sessions: List<FocusSession>, events: List<BehaviorEvent>,
                   zone: ZoneId = ZoneId.systemDefault()): PracticeRecord {
    val range = day.minusDays(6)..day
    val done = sessions.filter { it.status == SessionStatus.COMPLETED && it.completedMinutes > 0 &&
        it.startedAt.atZone(zone).toLocalDate() in range }
    val week = events.filter { it.timestamp.atZone(zone).toLocalDate() in range }
    val exits = week.filter { it.eventType == BehaviorEventType.URGE_RESISTED }.map { it.timestamp }.sorted()
    val returns = done.filter { session ->
        val found = exits.binarySearch(session.startedAt)
        val i = if (found < 0) -found - 2 else found
        session.completedMinutes >= 5 && i >= 0 && session.startedAt <= exits[i].plusSeconds(900) &&
            session.startedAt.atZone(zone).toLocalDate() == exits[i].atZone(zone).toLocalDate()
    }.map { it.startedAt.atZone(zone).toLocalDate() }.distinct().size
    return PracticeRecord(done.size, done.map { it.startedAt.atZone(zone).toLocalDate() }.distinct().size,
        done.maxOfOrNull { it.completedMinutes } ?: 0, returns, exits.size,
        week.count { it.eventType == BehaviorEventType.APP_UNLOCKED },
        week.count { it.eventType == BehaviorEventType.AUTO_REDIRECT }, done.sumOf { it.completedMinutes })
}

fun isReturnDay(day: LocalDate, sessions: List<FocusSession>, zone: ZoneId): Boolean {
    val previous = sessions.asSequence().filter { it.status == SessionStatus.COMPLETED && it.completedMinutes > 0 }
        .map { it.startedAt.atZone(zone).toLocalDate() }.filter { it < day }.maxOrNull() ?: return false
    return previous <= day.minusDays(3)
}
