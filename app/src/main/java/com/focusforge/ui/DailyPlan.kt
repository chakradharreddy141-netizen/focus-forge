package com.focusforge.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.home.HomeUiState
import com.focusforge.ui.stats.StatsUiState
import com.focusforge.domain.analytics.weeklyReview
import java.time.format.DateTimeFormatter

data class DailyPlan(val goal: Int, val cue: String)

fun android.content.Context.dailyPlan(): DailyPlan {
    val prefs = getSharedPreferences("quick-study", 0)
    return DailyPlan(prefs.getInt("goal", 10), prefs.getString("cue", null) ?: "Anytime")
}

@Composable
fun PlanDialog(onClose: () -> Unit, onSave: (DailyPlan) -> Unit) {
    val context = LocalContext.current
    val initial = remember { context.dailyPlan() }
    var goal by rememberSaveable { mutableIntStateOf(initial.goal) }
    var cue by rememberSaveable { mutableStateOf(initial.cue) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Make a daily plan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Daily focus target", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 25, 50).forEach { n ->
                        FilterChip(goal == n, { goal = n }, { Text("${n}m") })
                    }
                }
                Text("When will you start?", fontWeight = FontWeight.Bold)
                listOf("After breakfast", "After lunch", "After dinner", "Anytime").forEach { option ->
                    FilterChip(cue == option, { cue = option }, { Text(option) }, Modifier.fillMaxWidth())
                }
                Text("Today will show this cue and start with your chosen duration. Split it into shorter sessions anytime.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = {
            Button(onClick = {
                context.getSharedPreferences("quick-study", 0).edit()
                    .putInt("goal", goal).putInt("duration", goal).putString("cue", cue).apply()
                onSave(DailyPlan(goal, cue))
            }) { Text("Save plan") }
        }, dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
fun WeeklyCard(state: StatsUiState, openBlocks: () -> Unit) {
    val plan = LocalContext.current.dailyPlan()
    val week = weeklyReview(state.today, state.focusHistory,
        if (state.hasUsagePermission) state.screenHistory else emptyMap(), plan.goal)
    val date = DateTimeFormatter.ofPattern("MMM d")
    val repeated = remember(state.today, state.appAttempts) {
        com.focusforge.domain.analytics.repeatedDistraction(state.today, state.appAttempts)
    }
    val routine = remember(state.focusSessions, state.today) {
        val zone = java.time.ZoneId.systemDefault()
        com.focusforge.domain.analytics.routineInsight(state.today, state.focusSessions.map {
            it.startedAt.atZone(zone).toLocalDateTime()
        })
    }
    val todayMinutes = state.focusHistory[state.today] ?: 0
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (repeated != null) {
                Text("Repeated distraction", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("${repeated.app} · ${repeated.attempts} blocked attempts across ${repeated.days} days",
                    style = MaterialTheme.typography.titleMedium)
                Text("This pattern repeated in the last 7 days. Try a scheduled block during study or work.")
                OutlinedButton(onClick = openBlocks) { Text("Review blocking") }
                HorizontalDivider()
            }
            if (routine != null) {
                Text("Your ${routine.time} rhythm", style = MaterialTheme.typography.titleMedium)
                Text("On ${routine.days} of the last 14 days, you finished a session you started ${if (routine.time == "night") "at night" else "in the ${routine.time}"}. Try that time again.")
            }
            if (state.focusHistory.keys.none { it < state.today } && week.minutes == 0 && week.screenReduction == null &&
                state.appAttempts.none { it.key in state.today.minusDays(7)..state.today.minusDays(1) }) {
                Text(if (todayMinutes == 0) "Your first focus day" else "$todayMinutes min focused today",
                    style = MaterialTheme.typography.titleLarge)
                Text(when {
                    todayMinutes == 0 -> "Choose one small task on Today. Finish 10 minutes to earn Spark and plant your first pine."
                    todayMinutes < 10 -> "Just ${10 - todayMinutes} more minutes today to earn Spark."
                    todayMinutes < plan.goal -> "Spark earned. You have ${plan.goal - todayMinutes} minutes left on today’s plan."
                    else -> "Daily goal reached. Give yourself a break and come back tomorrow."
                })
                Text("Your weekly review uses finished days. Today’s minutes appear there tomorrow.",
                    style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            Text("Weekly review   ·   ${state.today.minusDays(7).format(date)} – ${state.today.minusDays(1).format(date)}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("${week.minutes} min  ·  ${week.activeDays} focus " + if (week.activeDays == 1) "day" else "days", style = MaterialTheme.typography.titleLarge)
            com.focusforge.ui.home.WeekChart(state.today.minusDays(1), state.focusHistory, plan.goal, state.appAttempts)
            Text("Reached your ${plan.goal} min target on ${week.goalDays} of 7 days.")
            week.difference?.let { change ->
                Text(when {
                    change > 0 -> "$change more focus minutes than the previous week."
                    change < 0 -> "${-change} fewer focus minutes than the previous week."
                    else -> "You matched the previous week’s focus time."
                })
            }
            val delta = week.screenReduction
            Text(when {
                delta == null -> "Screen-time comparison needs 14 days of usage records before today."
                delta > 0 -> "Estimated time reclaimed · $delta min less screen time than the previous week."
                delta < 0 -> "${-delta} min more recorded screen time than the previous week."
                else -> "Recorded screen time held steady."
            }, style = MaterialTheme.typography.bodyMedium)
            val cue = if (plan.cue == "Anytime") "Today" else plan.cue
            Text(when {
                todayMinutes >= plan.goal -> "Today’s goal is complete. Let the next break be screen-free."
                todayMinutes > 0 -> "You have ${plan.goal - todayMinutes} minutes left today. Take a break before the next session."
                week.activeDays == 0 -> "$cue, try 10 minutes on one task. Put your phone face down."
                week.goalDays >= 5 -> "Keep this rhythm. Protect your usual time and leave room for a day off."
                plan.goal > 10 && week.activeDays > week.goalDays -> "$cue, split your target into two blocks. Start with 10 minutes."
                else -> "Your strongest day was ${week.bestDay?.format(DateTimeFormatter.ofPattern("EEEE"))}. Repeat that routine one extra day."
            }, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun MedalShelf(days: Int, openClock: () -> Unit) {
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your collection", style = MaterialTheme.typography.titleLarge)
            Text(if (days == 1) "1 day with 10+ focus minutes. Rest days keep your progress." else "$days days with 10+ focus minutes. Rest days keep your progress.")
            val milestones = listOf(1 to "Spark", 3 to "Aurora", 7 to "Orchid", 30 to "Orbit")
            var picked by remember(days) { mutableIntStateOf(milestones.firstOrNull { it.first > days }?.first ?: 30) }
            Row(Modifier.fillMaxWidth()) {
                milestones.forEach { (target, name) ->
                    Column(Modifier.weight(1f).clickable { picked = target }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Medal(target, days, picked == target)
                        Text(name, style = MaterialTheme.typography.labelMedium,
                            color = if (picked == target) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            AnimatedContent(picked, label = "Medal details") { target ->
                val reward = when (target) {
                    1 -> "Grow your first pine"
                    3 -> "Unlock the Aurora clock"
                    7 -> "Unlock the Orchid clock"
                    else -> "Complete your 30-pine forest"
                }
                Text(if (days >= target) "Earned · " + when (target) {
                    1 -> "Your first pine"
                    3 -> "Aurora clock"
                    7 -> "Orchid clock"
                    else -> "30-pine forest"
                } else if (target == 1) "$reward · 10 min today" else "$reward · $days of $target days",
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (days >= 3) OutlinedButton(onClick = openClock) { Text("Explore clock themes") }
        }
    }
}

@Composable
fun Promotion(state: HomeUiState) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    val rank = state.rank.currentRank
    var title by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.loaded, rank.level) {
        if (!state.loaded) return@LaunchedEffect
        val seen = prefs.getInt("seenRank", rank.level)
        if (rank.level > seen) title = rank.title
        prefs.edit().putInt("seenRank", maxOf(seen, rank.level)).apply()
    }
    if (title.isNotEmpty()) {
        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
        AlertDialog(onDismissRequest = { title = "" }, icon = {
            AnimatedVisibility(visibleState = visible, enter = scaleIn(spring(.55f, 250f)) + fadeIn()) {
                Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(70.dp), tint = Color(0xFFF6BC6A))
            }
        }, title = { Text("You reached $title") }, text = {
            Text("${state.rank.totalXp} XP earned. Take a moment to notice what worked today.")
        }, confirmButton = { Button(onClick = { title = "" }) { Text("Continue") } })
    }
}

@Composable
internal fun Medal(target: Int, days: Int, picked: Boolean) {
    val earned = days >= target
    val accent = when (target) {
        1 -> Color(0xFFFFBD66)
        3 -> Color(0xFF63EBC4)
        7 -> Color(0xFFE7A6FF)
        else -> Color(0xFF99C5FF)
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val lift by animateFloatAsState(if (!shown) .65f else if (picked) 1f else .85f,
        spring(.54f, 260f), label = "Medal lift")
    val fill by animateFloatAsState(if (shown) (days.toFloat()/target).coerceAtMost(1f) else 0f,
        tween(650), label = "Medal progress")
    Box(Modifier.size(58.dp).graphicsLayer {
        scaleX = lift; scaleY = lift; rotationZ = (1 - lift) * -23f
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = this.size.minDimension * .44f
            drawCircle(Color(0xFF19282C), radius)
            val origin = center - Offset(radius, radius)
            val diameter = Size(radius * 2, radius * 2)
            drawCircle(accent.copy(.24f), radius, style = Stroke(2.dp.toPx()))
            drawArc(accent, -90f, 360f * fill, false, origin, diameter, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            if (earned) drawCircle(Brush.linearGradient(listOf(Color.White, accent, accent.copy(.68f))), radius * .81f)
        }
        Icon(when (target) {
            1 -> Icons.Outlined.Bolt
            3 -> Icons.Outlined.Landscape
            7 -> Icons.Outlined.LocalFlorist
            else -> Icons.Outlined.EmojiEvents
        }, if (earned) "Earned" else "$days of $target days", tint = if (earned) Color(0xFF172425) else accent)
    }
}
