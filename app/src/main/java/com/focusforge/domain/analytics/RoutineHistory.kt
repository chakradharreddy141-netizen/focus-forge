package com.focusforge.domain.analytics

import java.time.LocalDate

/** Titles and instructions are saved together, so later copy changes never rewrite a check-in. */
data class RoutineStamp(val title: String, val action: String) {
    val encoded get() = "$title|$action"
    companion object {
        val unknown = RoutineStamp("Previous plan", "The original routine wasn’t saved with this entry.")
        fun decode(value: String?): RoutineStamp? {
            val parts = value?.split('|', limit = 2) ?: return null
            if (parts.size != 2 || parts.any { it.isBlank() || it.length > 220 }) return null
            return RoutineStamp(parts[0], parts[1])
        }
    }
}

fun stampForDate(date: LocalDate, answered: Boolean, saved: String?, changes: Map<LocalDate, String>,
                 current: RoutineStamp): RoutineStamp {
    RoutineStamp.decode(saved)?.let { return it }
    if (answered) return RoutineStamp.unknown
    val last = changes.keys.filter { it <= date }.maxOrNull()
    return if (last == null) current else RoutineStamp.decode(changes[last]) ?: current
}

fun canCreditPlan(date: LocalDate, today: LocalDate, kept: Boolean, known: Boolean) =
    known && kept && date in today.minusDays(1)..today

/** Compare only paired weekdays with actual check-ins for the same routine. */
fun routineTrend(today: LocalDate, answers: Map<LocalDate, Boolean>,
                 stamps: Map<LocalDate, String>, target: RoutineStamp): String? {
    if (target == RoutineStamp.unknown) return null
    val paired = (0L..6L).mapNotNull { n ->
        val now = today.minusDays(n)
        val prior = now.minusDays(7)
        if (stamps[now] != target.encoded || stamps[prior] != target.encoded) return@mapNotNull null
        val a = answers[prior] ?: return@mapNotNull null
        val b = answers[now] ?: return@mapNotNull null
        a to b
    }
    if (paired.size < 3) return null
    val a = paired.count { it.first }
    val b = paired.count { it.second }
    return "${target.title} · On ${paired.size} matching weekdays you kept your plan $b times this week and $a last week."
}

/** Small-sample observations only. Never substitute a missing day with zero. */
fun reviewObservation(rows: List<DailyCheck>, stamps: Map<LocalDate, String>, target: RoutineStamp): String? {
    val days = rows.associateBy { it.day }.values.filter {
        stamps[it.day] == target.encoded && it.minutes in 0..1440
    }.sortedBy { it.day }
    if (target == RoutineStamp.unknown || days.isEmpty()) return null
    val recent = days.takeLast(7)
    val misses = recent.count { it.worked == false }
    val friction = recent.count { it.interrupted }
    if (misses >= 2) return "You reported $misses missed blocks in ${recent.size} check-ins. Test the rule in Protect before changing the hours."
    if (friction >= 2) return "Blocking interrupted a useful task on $friction of your last ${recent.size} logged days. Try blocking just the feed."
    val kept = days.filter { it.followed }
    val missed = days.filterNot { it.followed }
    val a = summarizeChecks(kept, days.first().day, days.last().day).typicalMinutes ?: return null
    val b = summarizeChecks(missed, days.first().day, days.last().day).typicalMinutes ?: return null
    return "${target.title} · Median unwanted scrolling was $a min on ${kept.size} days you kept the plan and $b min on ${missed.size} days you missed it."
}
