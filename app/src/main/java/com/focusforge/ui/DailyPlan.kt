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
import com.focusforge.domain.engine.Profile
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

enum class Trigger(val moment: String, val action: String) {
    WAKE("Before I get out of bed", "Leave the phone charging until breakfast."),
    STUCK("When a task gets difficult", "Write down the smallest step you can finish."),
    BREAK("During a short break", "Stand up and stretch before opening a feed."),
    NIGHT("When I should be asleep", "Set tomorrow’s first task, then put the phone away.")
}

fun Trigger?.routine(): Profile = when (this) {
    Trigger.NIGHT -> Profile.SLEEP
    Trigger.WAKE -> Profile.MORNING
    Trigger.STUCK -> Profile.WORK
    else -> Profile.ALWAYS
}

fun Trigger.appliesAt(hour: Int) = when (this) {
    Trigger.NIGHT -> hour >= 21 || hour < 5
    Trigger.WAKE -> hour in 5..9
    Trigger.STUCK, Trigger.BREAK -> true
}

data class DailyPlan(val goal: Int, val cue: String, val trigger: Trigger? = null, val lead: String = "auto") {
    fun protectFirst(hasRules: Boolean) = when (lead) {
        "focus" -> false
        "protect" -> true
        else -> hasRules && trigger != Trigger.STUCK
    }
}

fun android.content.Context.dailyPlan(): DailyPlan {
    val prefs = getSharedPreferences("quick-study", 0)
    return DailyPlan(prefs.getInt("goal", 10), prefs.getString("cue", null) ?: "Anytime",
        Trigger.entries.find { it.name == prefs.getString("trigger", null) }, prefs.getString("lead", null) ?: "auto")
}

@Composable
fun PlanDialog(onClose: () -> Unit, onboarding: Boolean = false, selected: Trigger? = null, onSave: (DailyPlan) -> Unit) {
    val context = LocalContext.current
    val initial = remember { context.dailyPlan() }
    var goal by rememberSaveable { mutableIntStateOf(initial.goal) }
    var cue by rememberSaveable { mutableStateOf(initial.cue) }
    var trigger by rememberSaveable { mutableStateOf(if (onboarding) selected else initial.trigger) }
    var lead by rememberSaveable { mutableStateOf(if (onboarding) "focus" else initial.lead) }
    var picking by rememberSaveable { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, title = { Text("My daily plan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!onboarding) {
                    Text("Show first on Today", fontWeight = FontWeight.Bold)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "Auto", "protect" to "Protect", "focus" to "Focus").forEach { (id, label) ->
                            FilterChip(lead == id, { lead = id }, { Text(label) })
                        }
                    }
                }
                if (lead != "protect") {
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
                }
                if (lead == "protect") {
                    Text("Your routine", fontWeight = FontWeight.Bold)
                    Text("Rule hours stay as saved in Protect.", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { picking = !picking }) {
                    Text(trigger?.moment ?: "Choose a distraction trigger")
                }
                if (picking) {
                    Trigger.entries.forEach { option ->
                        TextButton(onClick = { trigger = option; picking = false }) { Text(option.moment) }
                    }
                    TextButton(onClick = { trigger = null; picking = false }) { Text("No prompt") }
                }
                Text(trigger?.action ?: if (lead == "protect") "Your limits remain in Protect." else "You can split the target into shorter sessions.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = {
            Button(onClick = {
                context.getSharedPreferences("quick-study", 0).edit()
                    .putString("lead", lead).putInt("goal", goal).apply { if (onboarding) putInt("duration", goal) }.putString("cue", cue).putString("trigger", trigger?.name)
                    .putString("planAt/${java.time.LocalDate.now()}", DailyPlan(goal, cue, trigger, lead).stamp().encoded).apply()
                onSave(DailyPlan(goal, cue, trigger, lead))
            }) { Text("Save plan") }
        }, dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable
fun WeeklyCard(state: StatsUiState, openBlocks: () -> Unit) {
    val plan = LocalContext.current.dailyPlan()
    // Usage has its own paired-day comparison. Missing data must never imply a reduction.
    val week = weeklyReview(state.today, state.focusHistory, emptyMap(), plan.goal)
    val date = DateTimeFormatter.ofPattern("MMM d")
    val repeated = remember(state.today, state.appAttempts) {
        com.focusforge.domain.analytics.repeatedDistraction(state.today, state.appAttempts)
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
            if (state.focusHistory.keys.none { it < state.today } && week.minutes == 0 && week.screenReduction == null &&
                state.appAttempts.none { it.key in state.today.minusDays(7)..state.today.minusDays(1) }) {
                Text(if (todayMinutes == 0) "Your first focus day" else "$todayMinutes min focused today",
                    style = MaterialTheme.typography.titleLarge)
                Text(when {
                    todayMinutes == 0 -> "Start a timer on Today. Your saved sessions will appear here."
                    todayMinutes < plan.goal -> "${plan.goal - todayMinutes} min left on your daily goal."
                    else -> "You reached your ${plan.goal} min goal."
                })
                if (todayMinutes > 0) com.focusforge.ui.home.WeekChart(state.today, state.focusHistory, plan.goal, state.appAttempts)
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
            if (delta != null) Text(when {
                delta > 0 -> "$delta min less screen time than the previous week."
                delta < 0 -> "${-delta} min more recorded screen time than the previous week."
                else -> "Recorded screen time held steady."
            }, style = MaterialTheme.typography.bodyMedium)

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
                } else if (target == 1) "$reward · one practice day" else "$reward · $days of $target days",
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (days >= 3) OutlinedButton(onClick = openClock) { Text("Explore clock themes") }
        }
    }
}

@Composable
internal fun showRanks() = LocalContext.current.getSharedPreferences("quick-study", 0).getBoolean("showRank", true)

@Composable
fun Promotion(state: HomeUiState) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    val rank = state.rank.currentRank
    var title by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.loaded, rank.level) {
        if (!state.loaded) return@LaunchedEffect
        val seen = prefs.getInt("seenRank", rank.level)
        if (rank.level > seen) title = rank.displayTitle
        prefs.edit().putInt("seenRank", maxOf(seen, rank.level)).apply()
    }
    if (title.isNotEmpty()) {
        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
        AlertDialog(onDismissRequest = { title = "" }, icon = {
            AnimatedVisibility(visibleState = visible, enter = scaleIn(spring(.55f, 250f)) + fadeIn()) {
                Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(70.dp), tint = Color(0xFFF6BC6A))
            }
        }, title = { Text("You reached $title") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${state.rank.totalXp} lifetime XP  ·  +${state.earnedToday} today", fontWeight = FontWeight.SemiBold)
                val count = state.medalDays
                Text(if (count > 0) "$count practice " + (if (count == 1) "day" else "days") +
                    " in your forest. A rest day keeps every tree." else "Your progress stays with you on rest days.")
                androidx.compose.material3.LinearProgressIndicator(progress = { rank.level / 18f }, modifier = Modifier.fillMaxWidth())
                Text("Level ${rank.level} of 18", style = MaterialTheme.typography.labelMedium)
            }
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
