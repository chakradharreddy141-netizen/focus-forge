package com.focusforge.domain.engine

import com.focusforge.domain.model.BlockRule
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

enum class Profile(val label: String, val start: LocalTime?, val end: LocalTime?, val weekdays: Boolean = false) {
    STUDY("Evening", LocalTime.of(18, 0), LocalTime.of(20, 0)),
    WORK("Deep work", LocalTime.of(9, 0), LocalTime.of(17, 0), true),
    SLEEP("Wind down", LocalTime.of(22, 0), LocalTime.of(7, 0)),
    MORNING("Morning", LocalTime.of(5, 0), LocalTime.of(9, 0)),
    ALWAYS("Everyday", null, null);

    val days get() = DayOfWeek.entries.filter { !weekdays || it.value <= 5 }.toSet()
    val description get() = if (start == null) "Every day" else "$start – $end · " + if (weekdays) "Mon–Fri" else "Every day"
}

fun BlockRule.lockedAt(now: Instant) = isEnabled && isNuclearMode &&
    (nuclearExpiresAt == null || now < nuclearExpiresAt)

data class RuleSchedule(val label: String, val start: LocalTime?, val end: LocalTime?, val days: Set<DayOfWeek>) {
    init {
        require(days.isNotEmpty())
        require((start == null && end == null && days.size == 7) ||
            (start != null && end != null && start != end))
    }
}

fun Profile.schedule() = RuleSchedule(label, start, end, days)

fun scheduleEdits(expected: List<BlockRule>, current: List<BlockRule>, profile: Profile, now: Instant) =
    scheduleEdits(expected, current, profile.schedule(), now)

fun scheduleEdits(expected: List<BlockRule>, current: List<BlockRule>, profile: RuleSchedule, now: Instant): List<BlockRule>? {
    val byId = current.associateBy { it.id }
    if (expected.isEmpty() || expected.any { !it.isEnabled || it.lockedAt(now) || it != byId[it.id] }) return null
    return expected.map { it.copy(scheduleStart = profile.start, scheduleEnd = profile.end, daysOfWeek = profile.days) }
}

fun BlockRule.routineLabel(): String = when {
    scheduleStart == null || scheduleEnd == null -> "Everyday"
    else -> Profile.entries.firstOrNull {
        it.start == scheduleStart && it.end == scheduleEnd &&
            (it.days == daysOfWeek || (daysOfWeek.isEmpty() && it.days.size == 7))
    }?.label ?: "My hours"
}

/** Return the next actual boundary, including a start on the previous local day. */
fun BlockRule.nextBoundary(now: java.time.ZonedDateTime): java.time.ZonedDateTime? {
    if (!isEnabled) return null
    if (lockedAt(now.toInstant())) return nuclearExpiresAt?.atZone(now.zone)
    val start = scheduleStart ?: return null
    val end = scheduleEnd ?: return null
    return (-1L..7L).asSequence().map { now.toLocalDate().plusDays(it) }
        .filter { daysOfWeek.isEmpty() || it.dayOfWeek in daysOfWeek }
        .flatMap { day ->
            sequenceOf(day.atTime(start).atZone(now.zone),
                day.plusDays(if (end < start) 1 else 0).atTime(end).atZone(now.zone))
        }.filter { it > now }.minOrNull()
}
