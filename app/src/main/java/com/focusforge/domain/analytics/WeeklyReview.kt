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
