package com.focusforge.domain.analytics

import com.focusforge.domain.model.*
import java.time.*

/** A practice day is unique even if three different things went well. Missing evidence is neutral. */
data class PracticeDays(
    val focus: Set<LocalDate>,
    val choices: Set<LocalDate>,
    val reports: Set<LocalDate>
) {
    val freedom = choices + reports
    val all = focus + freedom
    fun within(first: LocalDate, last: LocalDate) = PracticeDays(
        focus.filterTo(mutableSetOf()) { it in first..last },
        choices.filterTo(mutableSetOf()) { it in first..last },
        reports.filterTo(mutableSetOf()) { it in first..last })
}

fun practiceDays(today: LocalDate, minutes: Map<LocalDate, Int>, exits: Set<LocalDate>,
                 reports: Set<LocalDate>) = PracticeDays(
    minutes.filter { (day, total) -> day <= today && total >= 10 }.keys,
    exits.filterTo(mutableSetOf()) { it <= today }, reports.filterTo(mutableSetOf()) { it <= today })

data class Coaching(val evidence: String, val action: String, val target: ReviewAction = ReviewAction.HOURS)
fun nextExperiment(today: LocalDate, events: List<BehaviorEvent>, focus: Map<LocalDate, Int>,
                   interruptions: Int, goal: Int, zone: ZoneId = ZoneId.systemDefault()): Coaching? {
    val recent = events.filter { it.timestamp.atZone(zone).toLocalDate() in today.minusDays(6)..today }
    val review = choiceReview(today, recent, zone)
    val short = focus.count { (day, total) -> day in today.minusDays(6)..today && total in 1 until goal }
    val last = focus.filter { (d, value) -> d < today && value > 0 }.keys.maxOrNull()
    val peak = review.suggested
    return when {
        interruptions >= 2 -> Coaching("Blocking got in the way on $interruptions logged days this week.",
            "Try protecting just the feed or narrowing the hours.")
        review.repeatDays >= 2 -> Coaching("You took another pass within 30 minutes on ${review.repeatDays} days this week.",
            "Try a one-minute pass or a longer pause before reopening.", ReviewAction.PASSES)
        peak != null -> Coaching("${peak.passes} passes across ${peak.passDays} days between %02d:00 and %02d:00.".format(peak.hour, peak.hour + 4),
            when (peak.hour) {
                20, 0 -> "Try starting Wind down a little earlier."
                4, 8 -> "Try keeping feeds closed until after breakfast."
                else -> "Try a short block during those hours."
            })
        last != null && last <= today.minusDays(3) && (focus[today] ?: 0) == 0 ->
            Coaching("Your last session was ${java.time.temporal.ChronoUnit.DAYS.between(last, today)} days ago.",
                "Five minutes is enough for a fresh start.", ReviewAction.FOCUS)
        short >= 3 -> Coaching("You focused for less than your $goal min target on $short days this week.",
            "Try a smaller target or split the time across sessions.", ReviewAction.FOCUS)
        else -> null
    }
}
