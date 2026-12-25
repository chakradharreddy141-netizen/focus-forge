package com.focusforge.domain.analytics

import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.BehaviorEventType.*
import com.focusforge.domain.model.JournalMood
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.SessionStatus
import java.time.*

data class DecisionBand(val hour: Int, val passes: Int, val exits: Int, val passDays: Int) {
    val total get() = passes + exits
    val label get() = "%02d–%02d".format(hour, hour + 4)
}

data class ChoiceReview(
    val bands: List<DecisionBand>,
    val recent: Pair<Int, Int>,
    val previous: Pair<Int, Int>,
    val mood: JournalMood?,
    val moodCount: Int,
    val repeatPairs: Int,
    val repeatDays: Int
) {
    val suggested get() = bands.filter { it.passDays >= 3 && it.passes >= 4 }
        .sortedWith(compareByDescending<DecisionBand> { it.passDays }.thenByDescending { it.passes })
        .let { choices -> choices.firstOrNull()?.takeUnless { best ->
            choices.drop(1).any { it.passDays == best.passDays && it.passes == best.passes }
        } }
}

// One event per decision. Journal rows and instant redirects are deliberately excluded.
fun choiceReview(today: LocalDate, events: List<BehaviorEvent>, zone: ZoneId = ZoneId.systemDefault()): ChoiceReview {
    val rows = events.asSequence().filter { it.eventType == APP_UNLOCKED || it.eventType == URGE_RESISTED }
        .map { it to it.timestamp.atZone(zone) }
        .filter { it.second.toLocalDate() in today.minusDays(13)..today }.toList()
    val bands = (0..20 step 4).map { start ->
        val group = rows.filter { it.second.hour in start..(start + 3) }
        val passes = group.filter { it.first.eventType == APP_UNLOCKED }
        DecisionBand(start, passes.size, group.size - passes.size, passes.map { it.second.toLocalDate() }.distinct().size)
    }
    val passes = rows.filter { it.first.eventType == APP_UNLOCKED }
    val repeats = passes.filter { it.first.packageName.isNotBlank() }.groupBy { it.first.packageName }.values
        .flatMap { group -> group.sortedBy { it.first.timestamp }.zipWithNext().mapNotNull { (a,b) ->
            val gap = Duration.between(a.first.timestamp, b.first.timestamp).seconds
            if (gap in 1..1800) b.second.toLocalDate() else null
        } }
    val labels = passes.filter { it.first.mood != null }.groupBy { it.first.mood }
    val common = labels.values.maxOfOrNull { it.size } ?: 0
    val mood = labels.filterValues { it.size == common }.entries.singleOrNull()
        ?.takeIf { it.value.map { row -> row.second.toLocalDate() }.distinct().size >= 2 }?.key
    fun week(last: LocalDate): Pair<Int, Int> {
        val group = rows.filter { it.second.toLocalDate() in last.minusDays(6)..last }
        return group.count { it.first.eventType == URGE_RESISTED } to group.size
    }
    return ChoiceReview(bands, week(today), week(today.minusDays(7)), mood, common, repeats.size, repeats.distinct().size)
}

enum class Replacement(val title: String, val action: String) {
    TASK("When I avoid a task", "Write down the next small step. Give it two minutes."),
    HABIT("When I open out of habit", "Name one reason to continue. If none comes to mind, close the app."),
    REST("When I need a break", "Put the phone face down and stretch before deciding."),
    CONNECT("When I want company", "Pick one person to message and skip the feed."),
    PURPOSE("When I need something specific", "Finish the one thing you came for, then close the app."),
    NIGHT("When I should be asleep", "Leave the phone out of reach until morning."),
    WAKE("Before I get out of bed", "Wait until breakfast before checking a feed.")
}

data class ChoicePlan(val start: LocalDate, val hour: Int, val response: Replacement, val brief: Boolean) {
    init { require(hour in 0..20 && hour % 4 == 0) }
    val end get() = start.plusDays(6)
    val label get() = "%02d:00–%02d:00".format(hour, hour + 4)
    fun applies(time: LocalDateTime) = time.toLocalDate() in start..end && time.hour in hour..(hour + 3)
    fun limit(default: Int, time: LocalDateTime) = if (brief && applies(time)) 1 else default.coerceAtLeast(1)
}

data class FocusCredit(val priorDays: Int, val returned: Boolean)

fun focusCredit(today: LocalDate, sessions: List<FocusSession>, events: List<BehaviorEvent>, zone: ZoneId): FocusCredit {
    val days = sessions.asSequence().filter { it.status == SessionStatus.COMPLETED && it.completedMinutes > 0 }
        .filter { it.startedAt.atZone(zone).toLocalDate() in today.minusDays(6)..today }
        .groupBy { it.startedAt.atZone(zone).toLocalDate() }
    val prior = days.count { (date, saved) -> date < today && saved.sumOf { it.completedMinutes } >= 10 }
    val exits = events.filter { it.eventType == URGE_RESISTED && it.timestamp.atZone(zone).toLocalDate() == today }
    val returned = days[today].orEmpty().any { session ->
        session.completedMinutes >= 5 && exits.any { event ->
            !session.startedAt.isBefore(event.timestamp) && !session.startedAt.isAfter(event.timestamp.plusSeconds(900))
        }
    }
    return FocusCredit(prior, returned)
}
