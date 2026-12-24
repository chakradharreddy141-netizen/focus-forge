package com.focusforge.domain.analytics

import java.time.LocalDate

/** A fixed seven-day window. Changing the daily timer never moves its goalposts. */
data class PracticeWeek(val start: LocalDate, val days: Int, val minutes: Int) {
    init {
        require(days in 1..7 && minutes in 1..1440)
    }
    val end: LocalDate get() = start.plusDays(6)
    fun score(today: LocalDate, history: Map<LocalDate, Int>) =
        history.count { (date, count) -> date in start..end && date <= today && count >= minutes }
}

fun suggestedWeek(today: LocalDate, history: Map<LocalDate, Int>, goal: Int): PracticeWeek {
    val recent = history.filterKeys { it in today.minusDays(7)..today.minusDays(1) }
    val hits = recent.count { it.value >= goal }
    // When sessions regularly stop short, try a smaller commitment before adding days.
    val minutes = if (hits < 2 && goal > 10) 10 else goal
    val baseline = recent.count { it.value >= minutes }
    return PracticeWeek(today, (baseline + 1).coerceIn(2, 7), minutes)
}
