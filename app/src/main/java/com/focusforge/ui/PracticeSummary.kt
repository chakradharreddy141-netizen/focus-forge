package com.focusforge.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.*
import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.BehaviorEventType.*
import com.focusforge.ui.stats.StatsUiState
import java.time.*
import java.time.format.DateTimeFormatter

internal fun answers(prefs: SharedPreferences): Map<LocalDate, Boolean> = buildMap {
    val entries = prefs.all
    for (prefix in listOf("routine-", "check-")) {
        entries.forEach { (key, value) ->
            if (key.startsWith(prefix) && value is String) {
                val day = runCatching { LocalDate.parse(key.removePrefix(prefix)) }.getOrNull()
                val answer = if (prefix == "routine-") value else value.split('|').getOrNull(3)
                if (day != null) answer?.toBooleanStrictOrNull()?.let { put(day, it) }
            }
        }
    }
}

internal fun reportDays(prefs: SharedPreferences) = answers(prefs).filterValues { it }.keys

internal fun recordGap(context: Context, day: LocalDate) {
    val prefs = context.getSharedPreferences("connection", 0)
    val first = day.minusDays(27).toString()
    prefs.edit {
        putBoolean(day.toString(), true)
        prefs.all.keys.filter { it < first }.forEach { remove(it) }
    }
}

@Composable
private fun routineReports(): Map<LocalDate, Boolean> {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("routine-") == true || key?.startsWith("check-") == true) revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, revision) { answers(prefs) }
}

@Composable
internal fun StatsUiState.growth(): PracticeDays {
    val reports = routineReports()
    return remember(today, focusHistory, exits, reports) {
        practiceDays(today, focusHistory, exits, reports.filterValues { it }.keys)
    }
}

@Composable
internal fun TodayReview(day: LocalDate, review: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    val start = prefs.getString("studyStart", null)?.let { LocalDate.parse(it) } ?: return
    if (day !in start..start.plusDays(29) || prefs.contains("check-$day")) return
    TextButton(review) { Text("Day ${day.toEpochDay() - start.toEpochDay() + 1} of 30   ·   Check in today") }
}

@Composable
internal fun PracticeSummary(state: StatsUiState, protect: () -> Unit, focus: () -> Unit, insights: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("quick-study", 0)
    val gaps = context.getSharedPreferences("connection", 0)
    val today = state.today
    val dates = (6L downTo 0).map { today.minusDays(it) }
    val plan = context.dailyPlan()
    val reports = routineReports()
    val record = routineWeek(today, reports)
    val logged = record.kept + record.missed
    val week = practiceDays(today, state.focusHistory, state.exits, reports.filterValues { it }.keys)
        .within(dates.first(), today)
    val night = plan.trigger == Trigger.NIGHT
    val current = plan.stamp()
    val stamps = (0L..13L).map { today.minusDays(it) }.mapNotNull { day ->
        prefs.getString("answeredFor/$day", null)?.let { day to it }
    }.toMap()
    val same = reports.filterKeys { stamps[it] == current.encoded }
    val mixed = reports.keys.any { it in dates && stamps[it] != current.encoded }
    val title = if (mixed) "Your routines" else current.title
    val trend = routineTrend(today, reports, stamps, current)
    var picked by remember(today) { mutableStateOf(
        if (night && LocalTime.now().hour < 12 && today.minusDays(1) !in reports) today.minusDays(1) else today
    ) }
    val zone = ZoneId.systemDefault()
    val interruptionDays = dates.filter { it in same }.count { prefs.getString("check-$it", null)?.split('|')?.getOrNull(1) == "true" }
    val events = state.events.filter { it.timestamp.atZone(zone).toLocalDate() in dates }
    val failures = dates.filter { it in same }.count { prefs.getString("check-$it", null)?.split('|')?.getOrNull(2) == "false" }
    val advice = if (failures >= 2) Coaching("You reported missed blocks on $failures days.",
        "Open Check rules in Protect and confirm the app actually stops you.") else weeklySuggestion(today, same,
        nextExperiment(today, events, state.focusHistory, interruptionDays, plan.goal), state.blockingGoal)
    val comparison = if (state.hasUsagePermission) pairedWeek(today, state.screenHistory) else null
    val colors = MaterialTheme.colorScheme
    val green = if (colors.surface.red < .5f) Color(0xFF8ADBC6) else Color(0xFF166557)
    var explanation by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainer)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text("$title   ·   Last seven days", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        val headline = when {
            logged == 1 -> if (record.kept == 1) "One plan kept" else "One day missed"
            logged > 1 -> "Kept on ${record.kept} of $logged days"
            mixed -> "How did your plans go?"
            state.blockingGoal -> if (night) "How did bedtime go?" else "How did your plan go?"
            else -> "${dates.sumOf { state.focusHistory[it] ?: 0 }} min focused"
        }
        Text(headline, fontSize = 27.sp, lineHeight = 31.sp, fontFamily = FontFamily.Serif)
        if (logged > 0) Text(if (logged == 1) "Six days unreported" else "${record.missed} missed   ·   ${record.unreported} unreported",
            style = MaterialTheme.typography.bodyMedium)
        else Text("Pick a day to check in. You can log yesterday too.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            dates.forEach { date ->
                val chosen = picked == date
                val answer = reports[date]
                val status = when (answer) { true -> "Kept"; false -> "Missed"; null -> "Unreported" }
                Surface(onClick = { picked = date }, Modifier.weight(1f).semantics {
                    selected = chosen
                    contentDescription = "$date, $status"
                }, shape = RoundedCornerShape(12.dp),
                    color = if (chosen) colors.primaryContainer else Color.Transparent) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 9.dp)) {
                        Text(date.dayOfWeek.name.take(2), style = MaterialTheme.typography.labelSmall)
                        Text(date.dayOfMonth.toString(), fontWeight = FontWeight.Medium)
                        AnimatedContent(answer, label = "Plan status") { result ->
                            Box(Modifier.size(19.dp), contentAlignment = Alignment.Center) {
                                when (result) {
                                    true -> Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = green)
                                    false -> Icon(Icons.Outlined.Remove, null, Modifier.size(16.dp), tint = colors.primary)
                                    null -> Box(Modifier.size(5.dp).background(colors.onSurface.copy(.28f), RoundedCornerShape(4.dp)))
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        AnimatedContent(picked, label = "Day review") { date ->
            val rows = events.filter { it.timestamp.atZone(zone).toLocalDate() == date }
            val exits = rows.count { it.eventType == URGE_RESISTED }
            val passes = rows.count { it.eventType == APP_UNLOCKED }
            val redirects = rows.count { it.eventType == AUTO_REDIRECT }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(date.format(DateTimeFormatter.ofPattern("EEEE, MMM d")), fontWeight = FontWeight.SemiBold)
                val stamp = prefs.stampFor(date, current)
                if (mixed || stamp != current) Text(stamp.title, color = colors.primary, style = MaterialTheme.typography.labelLarge)
                Text(stamp.action, style = MaterialTheme.typography.bodyMedium)
                if (prefs.contains("check-$date")) {
                    Text(if (reports[date] == true) "Kept · 30-day check-in" else "Missed · 30-day check-in",
                        color = if (reports[date] == true) green else colors.primary)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(true to "Kept it", false to "Missed it").forEach { (value, label) ->
                            val checked = reports[date] == value
                            FilterChip(checked, {
                                prefs.recordAnswer(date, stamp, if (checked) null else value)
                            }, { Text(label) })
                        }
                    }
                }
                if (date >= today.minusDays(1) && stamp != RoutineStamp.unknown && showRanks() && reports[date] == null) {
                    Text("A kept plan earns 20 XP once, including exit credit.",
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                val counts = listOfNotNull(
                    state.focusHistory[date]?.takeIf { it > 0 }?.let { "$it min focused" },
                    if (exits > 0) "Chose to leave ×$exits" else null,
                    if (passes > 0) "$passes " + if (passes == 1) "pass" else "passes" else null,
                    if (redirects > 0) "$redirects automatic" else null)
                if (counts.isNotEmpty()) Text(counts.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                if (gaps.contains(date.toString())) Text("Protection was off for part of this day. Some activity may be missing.",
                    color = colors.primary, style = MaterialTheme.typography.bodySmall)
            }
        }
        trend?.let { Text(it, fontWeight = FontWeight.Medium, color = green) }
        if (comparison != null) {
            HorizontalDivider()
            Text("Screen time · ${comparison.summary}", fontWeight = FontWeight.SemiBold)
            Text("${comparison.before} → ${comparison.current} min/day across ${comparison.pairs} matching weekdays. Today is excluded.",
                style = MaterialTheme.typography.bodySmall)
        }
        TextButton({ explanation = !explanation }) {
            Text(if (explanation) "Hide activity" else "Activity   ·   ${week.all.size} of 7 days   ↓")
        }
        AnimatedVisibility(explanation) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("10+ min focus   ${week.focus.size}/7     ·     Chose to leave   ${week.choices.size}/7")
                Text("A tree grows when you focus for ten minutes, choose to leave or mark your plan kept. Each date counts once. Automatic redirects earn no XP. Only a kept plan logged today or the next day qualifies for credit.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (advice != null) {
            val key = "skip-${advice.target}/${current.title}"
            var hidden by remember(key, today) {
                mutableStateOf(prefs.getString(key, prefs.getString("skip-${advice.target}", "")).orEmpty() > today.toString())
            }
            var dismissed by remember(key) { mutableStateOf(false) }
            if (!hidden) {
                HorizontalDivider()
                Text(advice.evidence, fontWeight = FontWeight.SemiBold)
                Text(advice.action)
                if (advice.target == ReviewAction.PASSES) {
                    TextButton(insights) { Text("Explore a one-minute pass") }
                }
                val timer = advice.target == ReviewAction.FOCUS
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(if (timer) focus else protect) { Text(if (timer) "Open Focus" else "Review protection") }
                    TextButton({
                        prefs.edit { putString(key, today.plusDays(7).toString()) }
                        hidden = true
                        dismissed = true
                    }) { Text("Hide 7 days") }
                    TextButton({
                        prefs.edit { putString(key, today.plusDays(30).toString()) }
                        hidden = true
                        dismissed = true
                    }) { Text("Hide 30 days") }
                }
            } else if (dismissed) TextButton({
                prefs.edit { remove(key) }
                hidden = false
                dismissed = false
            }) { Text("Hidden until ${prefs.getString(key, "")}   ·   Undo") }
        }
        TextButton(insights) { Text("Review my habits  →") }
    }
}

@Composable
internal fun MonthChapter(state: StatsUiState, practice: PracticeDays) {
    val current = YearMonth.from(state.today)
    val first = practice.all.minOrNull()?.let { YearMonth.from(it) } ?: current
    var month by remember(current) { mutableStateOf(current) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f),
                fontFamily = FontFamily.Serif, fontSize = 23.sp)
            TextButton({ month = month.minusMonths(1) }, enabled = month > first) { Text("Earlier") }
            TextButton({ month = month.plusMonths(1) }, enabled = month < current) { Text("Later") }
        }
        AnimatedContent(month, label = "Monthly chapter") { page ->
            val record = practice.within(page.atDay(1), page.atEndOfMonth())
            val minutes = state.focusHistory.filterKeys { YearMonth.from(it) == page }.values.sum()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom) {
                    (1..page.lengthOfMonth()).forEach { number ->
                        val date = page.atDay(number)
                        val practiced = date in record.all
                        Box(Modifier.weight(1f).height(if (practiced) (23 + minOf(45, state.focusHistory[date] ?: 0)).dp else 6.dp)
                            .background(when {
                                date in record.freedom -> colors.tertiary
                                practiced -> colors.primary
                                else -> colors.onSurface.copy(.12f)
                            }, RoundedCornerShape(5.dp)))
                    }
                }
                fun count(n: Int, type: String) = "$n $type " + if (n == 1) "day" else "days"
                Text(count(record.all.size, "practice") + "  ·  $minutes min focused")
                Text(count(record.freedom.size, "exit or plan") + "  ·  " + count(record.focus.size, "focus"),
                    style = MaterialTheme.typography.bodyMedium)
                val marks = practice.all.sorted()
                listOf(1, 3, 7, 14, 30, 60, 100, 180, 365).forEach { target ->
                    marks.getOrNull(target - 1)?.takeIf { YearMonth.from(it) == page }?.let { date ->
                        Text("${date.format(DateTimeFormatter.ofPattern("MMM d"))}   ·   " +
                            if (target == 1) "First practice day" else "$target practice days", color = colors.primary)
                    }
                }
            }
        }
    }
}
