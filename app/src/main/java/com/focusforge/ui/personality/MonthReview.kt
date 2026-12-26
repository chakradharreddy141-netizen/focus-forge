package com.focusforge.ui.personality

import com.focusforge.ui.stampFor
import com.focusforge.ui.stamp
import com.focusforge.ui.recordAnswer
import com.focusforge.ui.dailyPlan
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.core.content.edit
import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.*
import java.time.*
import java.time.format.DateTimeFormatter

@Composable
internal fun PracticeLedger(r: PracticeRecord) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Beyond XP", fontSize = 26.sp, fontFamily = FontFamily.Serif)
        Text("Last seven days · includes today", style = MaterialTheme.typography.bodySmall)
        listOf(
            "Timer days" to "${r.days} of 7 days",
            "Longest session" to "${r.longest} min",
            "Chose to leave" to (if (r.exits + r.passes == 0) "No choices yet" else "${r.exits} of ${r.exits + r.passes}"),
            "Back to focus" to "${r.returns} " + if (r.returns == 1) "day" else "days"
        ).forEach { (label, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider()
        }
        Text("Back to focus counts days you started a session within 15 minutes of leaving a challenge and completed at least five minutes.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun daily(date: LocalDate, data: String?): DailyCheck? = runCatching {
    val parts = data!!.split('|')
    DailyCheck(date, parts[0].toInt(), parts[1].toBooleanStrict(), parts[2].toBooleanStrictOrNull(), parts[3].toBooleanStrict())
}.getOrNull()

@Composable
internal fun MonthReview(today: LocalDate, events: List<BehaviorEvent>) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    val current = LocalContext.current.dailyPlan().stamp()
    var begin by remember { mutableStateOf(prefs.getString("studyStart", null)?.let { LocalDate.parse(it) }) }
    val start = begin
    val end = start?.plusDays(29)
    var revision by remember { mutableIntStateOf(0) }
    var editing by remember(today) { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    val key = "check-$today"
    val rows = remember(start, today, revision) {
        if (start == null) emptyList() else (0L..29L).mapNotNull {
            val date = start.plusDays(it)
            if (date > today) null else daily(date, prefs.getString("check-$date", null))
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider()
        Text("Did I scroll less?", fontFamily = FontFamily.Serif, fontSize = 25.sp, lineHeight = 29.sp)
        if (start == null || end == null) {
            Text("Track unwanted scrolling and interruptions for 30 days. One optional check-in a day, stored on this phone.")
            OutlinedButton({ starting = true }) { Text("Try the 30-day review") }
        } else {
            val fmt = DateTimeFormatter.ofPattern("MMM d")
            Text("${start.format(fmt)} – ${end.format(fmt)}   ·   ${rows.size} of 30 logged", color = accent)
            val stamps = rows.associate { it.day to prefs.getString("answeredFor/${it.day}", "").orEmpty() }
            val observation = reviewObservation(rows, stamps, current)
            val maximum = maxOf(1, rows.maxOfOrNull { it.minutes } ?: 1)
            for (week in 0..1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(15) {
                    val date = start.plusDays(week * 15L + it)
                    val row = rows.firstOrNull { it.day == date }
                    val fraction by androidx.compose.animation.core.animateFloatAsState(
                        if (row != null) row.minutes.toFloat() / maximum else 0f, label = "Logged minutes")
                    Box(Modifier.weight(1f).padding(horizontal = 2.dp).height(34.dp)
                        .semantics { contentDescription = "$date, " + (row?.let { "${it.minutes} minutes" } ?: "unreported") },
                        contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth(.8f).height(if (row == null) 3.dp else (6 + 26 * fraction).dp)
                            .background(when {
                                row == null -> ink.copy(.15f)
                                row.followed -> accent
                                else -> ink.copy(.7f)
                            }, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                    }
                }
            }
            Text("Bar height shows unwanted minutes. A short grey line is a blank day.",
                style = MaterialTheme.typography.bodySmall, color = ink)
            if (observation != null) Text(observation, fontWeight = FontWeight.Medium)
            val summary = summarizeChecks(rows, start, end)
            if (rows.isNotEmpty()) {
                val recent = rows.last()
                Text((if (recent.day == today) "Today" else recent.day.format(fmt)) + " · ${recent.minutes} min of unwanted scrolling",
                    style = MaterialTheme.typography.titleMedium)
                Text("Followed the plan   ${summary.followed}/${summary.days}\nInterrupted a task   ${summary.interruptions}/${summary.days}" +
                    if (summary.observed > 0) "\nBlocking worked   ${summary.worked}/${summary.observed}" else "")
            }
            val exits = events.count { it.eventType == BehaviorEventType.URGE_RESISTED &&
                it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() in start..end }
            if (today <= end && exits > 0) Text(if (exits == 1) "You chose to leave once" else "You chose to leave $exits times", style = MaterialTheme.typography.bodySmall)
            val first = summarizeChecks(rows, start, start.plusDays(6)).typicalMinutes
            val last = summarizeChecks(rows, end.minusDays(6), end).typicalMinutes
            if (first != null && last != null && today >= end) {
                Text("Unwanted scrolling · median minutes per logged day", style = MaterialTheme.typography.labelLarge)
                Text("First week   $first min\nLast week   $last min", color = accent, fontSize = 20.sp, lineHeight = 26.sp)
            } else if (today >= end) Text("There were fewer than three check-ins in the first or last week. No comparison is available.", style = MaterialTheme.typography.bodySmall)
            else Text("Log at least three days in weeks one and four for a comparison on ${end.format(fmt)}.",
                style = MaterialTheme.typography.bodySmall)
            if (today in start..end) Button({ editing = true }) {
                Text(if (rows.any { it.day == today }) "Edit today" else "Check in today")
            }
            TextButton({ stopping = true }) { Text("Delete this review") }
        }
    }
    if (starting || stopping) AlertDialog(onDismissRequest = { starting = false; stopping = false },
        title = { Text(if (stopping) "Delete your check-ins?" else "Start today?") },
        text = { Text(if (stopping) "Removes all entries for this review. Your XP, sessions and rules stay."
            else "Estimate unwanted scrolling before bed. Record how protection worked and whether you followed your plan. No reminders or sharing. Stop and delete at any time.") },
        confirmButton = { TextButton({
            prefs.edit {
                if (stopping && start != null) {
                    repeat(30) {
                        val date = start.plusDays(it.toLong())
                        if (prefs.contains("check-$date")) {
                            remove("check-$date")
                            if (!prefs.contains("routine-$date")) remove("answeredFor/$date")
                        }
                    }
                    remove("studyStart")
                } else putString("studyStart", today.toString())
            }
            begin = if (stopping) null else today
            starting = false
            stopping = false
        }) { Text(if (stopping) "Delete" else "Start review") } },
        dismissButton = { TextButton({ starting = false; stopping = false }) { Text("Cancel") } })
    if (editing) {
        val stamp = prefs.stampFor(today, current)
        val entry = rows.find { it.day == today }
        var value by remember { mutableStateOf(entry?.minutes?.toString().orEmpty()) }
        val last = rows.lastOrNull { it.day < today }
        var friction by remember { mutableIntStateOf(if (entry == null) -1 else if (entry.interrupted) 0 else 1) }
        var routine by remember { mutableIntStateOf(when (entry?.followed ?: prefs.getString("routine-$today", null)?.toBooleanStrictOrNull()) {
            true -> 0
            false -> 1
            null -> -1
        }) }
        var works by remember { mutableIntStateOf(if (entry == null) -1 else when (entry.worked) { true -> 0; false -> 1; null -> 2 }) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("How was today?") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value, { if (it.length <= 4 && it.all(Char::isDigit)) value = it },
                    label = { Text("Unwanted scrolling (min)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (last != null && value.isEmpty()) TextButton({ value = last.minutes.toString() }) {
                    Text("Same as last entry · ${last.minutes} min")
                }
                Answer("Did the blocker interrupt a task you needed?", friction) { friction = it }
                Answer("Did blocking work when needed?", works, true) { works = it }
                Text(stamp.action, style = MaterialTheme.typography.bodySmall)
                Answer("Did you follow this plan?", routine) { routine = it }
            }
        }, confirmButton = { Button(enabled = value.toIntOrNull()?.let { it in 0..1440 } == true &&
            minOf(friction, routine, works) >= 0, onClick = {
            val worked = listOf(true, false, null)[works]
            prefs.recordAnswer(today, stamp, routine == 0, "$value|${friction == 0}|$worked|${routine == 0}")
            revision++
            editing = false
        }) { Text("Save") } }, dismissButton = { TextButton({ editing = false }) { Text("Cancel") } })
    }
}

@Composable
private fun Answer(label: String, choice: Int, unsure: Boolean = false, change: (Int) -> Unit) {
    Text(label)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Yes", "No", "Unsure").take(if (unsure) 3 else 2).forEachIndexed { i, option ->
            FilterChip(choice == i, { change(i) }, { Text(option) })
        }
    }
}
