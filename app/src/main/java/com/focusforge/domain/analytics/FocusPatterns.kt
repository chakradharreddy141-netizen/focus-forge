package com.focusforge.domain.analytics

import com.focusforge.domain.model.*
import java.time.LocalDate
import java.time.ZoneId

data class HabitWindow(val label: String, val passes: Int, val resisted: Int, val distinctDays: Int)
data class FocusPatterns(
    val windows: List<HabitWindow> = emptyList(),
    val finished: Int = 0,
    val abandoned: Int = 0,
    val longest: Int = 0,
    val bestDay: Int = 0,
    val activeDays: Int = 0
) {
    val suggestion get() = windows.filter { it.passes >= 3 && it.distinctDays >= 2 }
        .maxByOrNull { it.passes }
}

fun focusPatterns(today: LocalDate, sessions: List<FocusSession>, events: List<BehaviorEvent>,
                  zone: ZoneId = ZoneId.systemDefault()): FocusPatterns {
    val week = today.minusDays(6)..today
    val byWindow = events.filter { it.eventType == BehaviorEventType.APP_UNLOCKED ||
        it.eventType == BehaviorEventType.URGE_RESISTED }.map {
        it.timestamp.atZone(zone) to it.eventType
    }.filter { it.first.toLocalDate() in week }.groupBy { it.first.hour / 6 }
    val windows = listOf("00–06", "06–12", "12–18", "18–24").mapIndexed { i, label ->
        val group = byWindow[i].orEmpty()
        val passes = group.filter { it.second == BehaviorEventType.APP_UNLOCKED }
        HabitWindow(label, passes.size, group.size - passes.size,
            passes.map { it.first.toLocalDate() }.distinct().size)
    }
    val completed = sessions.filter { it.status == SessionStatus.COMPLETED && it.completedMinutes > 0 }
    val days = completed.groupBy { it.startedAt.atZone(zone).toLocalDate() }
        .mapValues { (_, group) -> group.sumOf { it.completedMinutes } }
    return FocusPatterns(windows, completed.count { it.startedAt.atZone(zone).toLocalDate() in week },
        sessions.count { it.status == SessionStatus.ABANDONED && it.startedAt.atZone(zone).toLocalDate() in week },
        completed.maxOfOrNull { it.completedMinutes } ?: 0, days.values.maxOrNull() ?: 0,
        days.count { it.key in week })
}

fun passOptions(limit: Int) = listOf(1, 3, 5, limit).filter { it in 1..limit }.distinct().sorted()

fun forestStage(days: Int) = listOf(0 to "Seed", 1 to "Sprout", 3 to "Sapling", 7 to "Grove",
    14 to "Woodland", 30 to "Forest", 60 to "Sanctuary", 100 to "Evergreen")
    .last { days.coerceAtLeast(0) >= it.first }.second
