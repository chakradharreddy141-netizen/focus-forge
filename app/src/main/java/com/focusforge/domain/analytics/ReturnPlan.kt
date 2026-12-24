package com.focusforge.domain.analytics

import java.time.LocalDate

fun returnGap(today: LocalDate, totals: Map<LocalDate, Int>): Long? {
    val last = totals.filter { it.key <= today && it.value > 0 }.keys.maxOrNull() ?: return null
    return (today.toEpochDay() - last.toEpochDay() - 1).takeIf { it >= 2 }
}

fun focusTrail(end: LocalDate, totals: Map<LocalDate, Int>) =
    (27L downTo 0L).map { end.minusDays(it) }.associateWith { (totals[it] ?: 0).coerceAtLeast(0) }
