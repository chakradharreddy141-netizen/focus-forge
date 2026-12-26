package com.focusforge.ui

import android.content.SharedPreferences
import androidx.core.content.edit
import com.focusforge.domain.analytics.*
import java.time.LocalDate

internal fun DailyPlan.stamp() = when (trigger) {
    Trigger.NIGHT -> RoutineStamp("Bedtime", trigger.action)
    Trigger.WAKE -> RoutineStamp("Morning routine", trigger.action)
    Trigger.BREAK -> RoutineStamp("Taking breaks", trigger.action)
    Trigger.STUCK -> RoutineStamp("Back to work", trigger.action)
    null -> if (lead == "protect") RoutineStamp("Protection", "Did you keep the limits you set?")
        else RoutineStamp("Focus", "Did you reach your $goal min goal? · $cue")
}

internal fun SharedPreferences.stampFor(day: LocalDate, current: RoutineStamp): RoutineStamp {
    val changes = all.mapNotNull { (key, v) ->
        if (key.startsWith("planAt/") && v is String)
            runCatching { LocalDate.parse(key.substringAfter('/')) to v }.getOrNull()
        else null
    }.toMap()
    return stampForDate(day, contains("routine-$day") || contains("check-$day"),
        getString("answeredFor/$day", null), changes, current)
}

internal fun SharedPreferences.recordAnswer(
    day: LocalDate, stamp: RoutineStamp, kept: Boolean?, full: String? = null,
    today: LocalDate = LocalDate.now()
) {
    if (day > today) return
    edit {
        if (full != null) {
            remove("routine-$day")
            putString("check-$day", full)
        } else putString("routine-$day", kept?.toString())
        if (kept == null) remove("answeredFor/$day")
        else putString("answeredFor/$day", stamp.encoded)
        if (canCreditPlan(day, today, kept == true, stamp != RoutineStamp.unknown)) {
            putString("award/$day", "pending")
        }
    }
}
