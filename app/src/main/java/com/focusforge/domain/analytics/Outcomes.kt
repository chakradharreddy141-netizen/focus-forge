package com.focusforge.domain.analytics

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

data class RoutineWeek(val kept: Int, val missed: Int, val unreported: Int)
fun routineWeek(today: LocalDate, reports: Map<LocalDate, Boolean>): RoutineWeek {
    val rows = reports.filterKeys { it in today.minusDays(6)..today }
    return RoutineWeek(rows.values.count { it }, rows.values.count { !it }, 7 - rows.size)
}

data class PairedWeek(val pairs: Int, val before: Int, val current: Int) {
    val change get() = current - before
    val summary get() = if (change == 0) "No change in the daily average" else
        "${abs(change)} min " + if (change > 0) "more per day" else "less per day"
}

/** Today's partial usage and days with no Android activity cannot support a comparison. */
fun pairedWeek(today: LocalDate, totals: Map<LocalDate, Int>): PairedWeek? {
    val pairs = (1L..7L).mapNotNull { offset ->
        val day = today.minusDays(offset)
        val a = totals[day.minusDays(7)] ?: return@mapNotNull null
        val b = totals[day] ?: return@mapNotNull null
        if (a in 1..1440 && b in 1..1440) a to b else null
    }
    if (pairs.size < 3) return null
    return PairedWeek(pairs.size, pairs.map { it.first }.average().roundToInt(),
        pairs.map { it.second }.average().roundToInt())
}

enum class ReviewAction { HOURS, PASSES, FOCUS, LIGHTER }
fun weeklySuggestion(today: LocalDate, reports: Map<LocalDate, Boolean>,
                     evidence: Coaching?, blocking: Boolean): Coaching? {
    val review = routineWeek(today, reports)
    if (evidence != null && (evidence.target != ReviewAction.FOCUS || !blocking)) return evidence
    return when {
        review.missed >= 3 -> Coaching("You marked ${review.missed} days as missed.",
            "Pick one app and a shorter window you can keep.", ReviewAction.HOURS)
        review.kept >= 5 && review.missed == 0 -> Coaching("You kept your routine on ${review.kept} days.",
            "If you need fewer interruptions, try narrowing one rule for a week.", ReviewAction.LIGHTER)
        else -> null
    }
}
