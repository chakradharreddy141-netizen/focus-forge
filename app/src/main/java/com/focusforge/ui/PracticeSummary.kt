package com.focusforge.ui

import android.content.Context
import android.content.SharedPreferences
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
import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.BehaviorEventType.*
import com.focusforge.ui.stats.StatsUiState
import java.time.*
import java.time.format.DateTimeFormatter

internal fun reportDays(prefs: SharedPreferences): Set<LocalDate> = prefs.all.mapNotNull { (key, value) ->
    val kept = when {
        key.startsWith("routine-") -> value == "true"
        key.startsWith("check-") -> (value as? String)?.split('|')?.getOrNull(3) == "true"
        else -> false
    }
    if (kept) runCatching { LocalDate.parse(key.substringAfter('-')) }.getOrNull() else null
}.toSet()

internal fun recordGap(context: Context, day: LocalDate) {
    val prefs = context.getSharedPreferences("connection", 0)
    val first = day.minusDays(27).toString()
    val editor = prefs.edit().putBoolean(day.toString(), true)
    prefs.all.keys.filter { it < first }.forEach { editor.remove(it) }
    editor.apply()
}

@Composable
internal fun StatsUiState.growth(): PracticeDays {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("routine-") == true || key?.startsWith("check-") == true) revision++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(today, focusHistory, exits, revision) {
        practiceDays(today, focusHistory, exits, reportDays(prefs))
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
    val all = state.growth()
    val week = all.within(dates.first(), today)
    val previous = all.within(today.minusDays(13), today.minusDays(7))
    var picked by remember(today) { mutableStateOf(today) }
    val zone = ZoneId.systemDefault()
    val interruptionDays = dates.count { prefs.getString("check-$it", null)?.split('|')?.getOrNull(1) == "true" }
    val events = state.events.filter { it.timestamp.atZone(zone).toLocalDate() in dates }
    val advice = nextExperiment(today, events, state.focusHistory, interruptionDays, context.dailyPlan().goal)
    val colors = MaterialTheme.colorScheme
    val green = if (colors.surface.red < .5f) Color(0xFF8ADBC6) else Color(0xFF166557)
    var explanation by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainer)
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text("Last seven days", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Text(if (week.all.isEmpty()) "Your week starts here" else
            "${week.all.size} " + if (week.all.size == 1) "day of practice" else "days of practice",
            fontSize = 27.sp, lineHeight = 31.sp, fontFamily = FontFamily.Serif)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            dates.forEach { date ->
                val chosen = picked == date
                val name = date.dayOfWeek.name.take(2)
                Surface(onClick = { picked = date }, Modifier.weight(1f), shape = RoundedCornerShape(11.dp),
                    color = if (chosen) colors.onSurface.copy(.095f) else Color.Transparent) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 9.dp)) {
                        Text(name, style = MaterialTheme.typography.labelSmall)
                        listOf((date in week.focus) to colors.primary, (date in week.freedom) to green).forEach { (yes, color) ->
                            val size by animateFloatAsState(if (yes) .74f else .22f, spring(.78f), label = "Practice mark")
                            Box(Modifier.fillMaxWidth(size).height(7.dp).background(
                                if (yes) color else colors.onSurface.copy(.16f), RoundedCornerShape(8.dp)))
                        }
                    }
                }
            }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Focus   ${week.focus.size}/7", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            Text("Freedom   ${week.freedom.size}/7", color = green, style = MaterialTheme.typography.labelLarge)
        }
        if (previous.all.isNotEmpty()) {
            Text("Previous seven days · ${previous.all.size} with practice", style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider()
        AnimatedContent(picked, label = "Day review") { date ->
            val rows = events.filter { it.timestamp.atZone(zone).toLocalDate() == date }
            val exits = rows.count { it.eventType == URGE_RESISTED }
            val passes = rows.count { it.eventType == APP_UNLOCKED }
            val redirects = rows.count { it.eventType == AUTO_REDIRECT }
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(date.format(DateTimeFormatter.ofPattern("EEEE, MMM d")) + " · ${state.focusHistory[date] ?: 0} min focused",
                    fontWeight = FontWeight.SemiBold)
                Text(if (exits + passes + redirects == 0) "No choices or redirects recorded."
                    else "${if (exits == 1) "1 exit" else "$exits exits"}  ·  " +
                        (if (passes == 1) "1 pass" else "$passes passes") + "  ·  $redirects automatic",
                    style = MaterialTheme.typography.bodyMedium)
                if (gaps.contains(date.toString())) Text("A protection gap was observed. Counts may be incomplete.",
                    color = colors.primary, style = MaterialTheme.typography.bodySmall)
                if (date in week.reports) Text("You marked your routine complete.", color = green)
            }
        }
        if (state.blockingGoal && picked == today) {
            val key = "routine-$today"
            var marked by remember(today) { mutableStateOf(prefs.getString(key, null)) }
            val checked = prefs.getString("check-$today", null) != null
            if (!checked) {
                Text("Did you follow your routine today?", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("true" to "Yes", "false" to "Not today").forEach { (value, label) ->
                        FilterChip(marked == value, {
                            marked = value.takeUnless { it == marked }
                            prefs.edit().putString(key, marked).apply()
                        }, { Text(label) })
                    }
                }
            }
        }
        TextButton({ explanation = !explanation }) { Text(if (explanation) "Less detail" else "What counts?") }
        if (explanation) Text("Focus means at least ten minutes. Freedom means a voluntary exit or a routine you marked complete. Each date counts once. Automatic redirects earn no points. A blank day tells us nothing about scrolling.",
            style = MaterialTheme.typography.bodyMedium)
        if (advice != null) {
            HorizontalDivider()
            Text(advice.evidence, fontWeight = FontWeight.SemiBold)
            Text(advice.action)
            val timer = advice.action.startsWith("Five") || advice.action.contains("target")
            OutlinedButton(if (timer) focus else protect) { Text(if (timer) "Open Focus" else "Review protection") }
        }
        if (advice == null && week.all.size >= 5) {
            Text("You practised on ${week.all.size} days this week. If prompts get in the way, try keeping just your most useful rule.")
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
                Text(count(record.freedom.size, "freedom") + "  ·  " + count(record.focus.size, "focus"),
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
