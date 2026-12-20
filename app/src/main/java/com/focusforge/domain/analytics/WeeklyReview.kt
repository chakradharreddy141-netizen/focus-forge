package com.focusforge.domain.analytics

import java.time.LocalDate

data class WeeklyReview(
    val minutes: Int,
    val activeDays: Int,
    val goalDays: Int,
    val difference: Int?,
    val screenReduction: Int?,
    val bestDay: LocalDate?
)

// Exclude today so that a partial day never looks like a screen-time improvement.
fun weeklyReview(today: LocalDate, focus: Map<LocalDate, Int>, screen: Map<LocalDate, Int>, goal: Int): WeeklyReview {
    val week = (1L..7L).map { today.minusDays(it) }
    val previous = week.map { it.minusDays(7) }
    fun List<LocalDate>.total(data: Map<LocalDate, Int>) = sumOf { data[it] ?: 0 }
    val minutes = week.total(focus)
    val last = previous.total(focus)
    return WeeklyReview(
        minutes, week.count { (focus[it] ?: 0) > 0 },
        week.count { (focus[it] ?: 0) >= goal },
        if (last > 0) minutes - last else null,
        if ((week + previous).all { (screen[it] ?: 0) > 0 }) previous.total(screen) - week.total(screen) else null,
        week.maxByOrNull { focus[it] ?: 0 }?.takeIf { minutes > 0 }
    )
}

fun earnedDays(previous: Int, totals: Collection<Int>) = maxOf(previous, totals.count { it >= 10 })

data class RoutineInsight(val time: String, val days: Int)
data class DistractionInsight(val app: String, val attempts: Int, val days: Int)

// Count distinct dates so repeatedly restarting a timer cannot create a routine.
fun routineInsight(today: LocalDate, starts: List<java.time.LocalDateTime>): RoutineInsight? {
    val groups = starts.filter { it.toLocalDate() in today.minusDays(13)..today }
        .groupBy { when (it.hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..21 -> "evening"
            else -> "night"
        } }.mapValues { (_, times) -> times.map { it.toLocalDate() }.distinct().size }
    val best = groups.maxByOrNull { it.value } ?: return null
    if (best.value < 3 || groups.values.count { it == best.value } > 1) return null
    return RoutineInsight(best.key, best.value)
}

fun repeatedDistraction(today: LocalDate, logs: Map<LocalDate, Map<String, Int>>): DistractionInsight? =
    logs.filterKeys { it in today.minusDays(6)..today }.values
        .flatMap { it.entries }.filter { it.value > 0 && it.key.isNotBlank() }
        .groupBy { it.key }.map { (app, records) ->
            DistractionInsight(app, records.sumOf { it.value }, records.size)
        }.filter { it.days >= 2 && it.attempts >= 3 }
        .sortedWith(compareByDescending<DistractionInsight> { it.days }.thenByDescending { it.attempts }.thenBy { it.app })
        .firstOrNull()
