package com.focusforge.domain.engine

import com.focusforge.domain.model.BlockRule
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime

enum class Profile(val label: String, val start: LocalTime?, val end: LocalTime?, val weekdays: Boolean = false) {
    STUDY("Study", LocalTime.of(18, 0), LocalTime.of(20, 0)),
    WORK("Work", LocalTime.of(9, 0), LocalTime.of(17, 0), true),
    SLEEP("Sleep", LocalTime.of(22, 0), LocalTime.of(7, 0)),
    ALWAYS("All day", null, null);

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
