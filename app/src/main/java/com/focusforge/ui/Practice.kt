package com.focusforge.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.domain.analytics.*
import com.focusforge.ui.stats.StatsUiState
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun Context.practiceWeek(): PracticeWeek? {
    val prefs = getSharedPreferences("quick-study", 0)
    val start = prefs.getString("weekStart", null) ?: return null
    return runCatching {
        PracticeWeek(LocalDate.parse(start), prefs.getInt("weekDays", 0), prefs.getInt("weekMinutes", 0))
    }.getOrNull()
}

@Composable
internal fun Practice(state: StatsUiState) {
    val context = LocalContext.current
    val today = state.today
    val plan = context.dailyPlan()
    val history = state.focusHistory
    val suggestion = suggestedWeek(today, history, plan.goal)
    var saved by remember { mutableStateOf(context.practiceWeek()) }
    val current = saved
    val active = current != null && today in current.start..current.end
    val date = DateTimeFormatter.ofPattern("MMM d")
    var editing by rememberSaveable { mutableStateOf(false) }
    val seed = if (active) current else suggestion
    var count by rememberSaveable(seed) { mutableIntStateOf(seed.days) }
    var minutes by rememberSaveable(seed) { mutableIntStateOf(seed.minutes) }
    val routine = remember(state.focusSessions, today) {
        val zone = ZoneId.systemDefault()
        routineInsight(today, state.focusSessions.map { it.startedAt.atZone(zone).toLocalDateTime() })
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (current != null && !editing) {
            val hits = current.score(today, history)
            Text("${current.start.format(date)} – ${current.end.format(date)}", color = MaterialTheme.colorScheme.primary)
            Text(if (hits > current.days) "$hits days at ${current.minutes} min · goal ${current.days}"
                else "$hits of ${current.days} days at ${current.minutes} min", style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(progress = { (hits.toFloat() / current.days).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
            if (active) {
                val available = current.end.toEpochDay() - today.toEpochDay() +
                    if ((history[today] ?: 0) < current.minutes) 1 else 0
                if (hits + available < current.days) {
                    Text("There are fewer days left than your target needs. You can adjust it and keep every session.")
                    TextButton(onClick = {
                        count = (hits + available.toInt()).coerceIn(1, 7)
                        editing = true
                    }) { Text("Review a smaller target") }
                }
                val left = current.minutes - (history[today] ?: 0)
                Text(when {
                    hits >= current.days -> "Week complete. The next plan opens ${current.end.plusDays(1).format(date)}."
                    left <= 0 -> "Today counts. Your next session can wait until tomorrow."
                    else -> "$left min left for today to count. Split it across sessions if you like."
                })
                TextButton(onClick = { editing = true }) { Text("Edit weekly target") }
            }
        }
        if (!active || editing) {
            Text(if (active) "Adjust this week" else "Next seven days", style = MaterialTheme.typography.titleLarge)
            val baseline = (1L..7L).count { (history[today.minusDays(it)] ?: 0) >= suggestion.minutes }
            if (!active) Text(when (baseline) {
                0 -> "Try two short sessions on separate days. Today counts."
                7 -> "You reached ${suggestion.minutes} minutes every day last week. Keep the pace or leave room for a day off."
                else -> "You reached ${suggestion.minutes} min on $baseline of the last 7 completed days. Try one more day."
            })
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { count-- }, enabled = count > 1) { Text("−", Modifier.semantics { contentDescription = "One fewer day" }) }
                Text("$count " + if (count == 1) "day" else "days", Modifier.padding(horizontal = 14.dp), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { count++ }, enabled = count < 7) { Text("+", Modifier.semantics { contentDescription = "One more day" }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 25, 50).forEach { n ->
                    FilterChip(minutes == n, { minutes = n }, { Text("$n min") })
                }
            }
            Text("Count a day after $minutes min of focus. Your daily goal stays at ${plan.goal} min.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                val week = PracticeWeek(seed.start, count, minutes)
                context.getSharedPreferences("quick-study", 0).edit()
                    .putString("weekStart", week.start.toString()).putInt("weekDays", count)
                    .putInt("weekMinutes", minutes).apply()
                saved = week
                editing = false
            }, modifier = Modifier.fillMaxWidth()) { Text(if (active) "Save changes" else "Start this week") }
            if (editing) TextButton(onClick = {
                count = seed.days
                minutes = seed.minutes
                editing = false
            }) { Text("Cancel") }
        }
        if (routine != null) {
            val time = if (routine.time == "night") "at night" else "in the ${routine.time}"
            Text("On ${routine.days} of the last 14 days you started a saved session $time. Try that window again.")
        }
    }
}
