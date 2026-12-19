package com.focusforge.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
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
                Text("Home will show this cue and start with your chosen duration. Split it into shorter sessions anytime.",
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
fun WeeklyCard(state: StatsUiState) {
    val plan = LocalContext.current.dailyPlan()
    val week = weeklyReview(state.today, state.focusHistory,
        if (state.hasUsagePermission) state.screenHistory else emptyMap(), plan.goal)
    val date = DateTimeFormatter.ofPattern("MMM d")
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Weekly review   ·   ${state.today.minusDays(7).format(date)} – ${state.today.minusDays(1).format(date)}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("${week.minutes} min  ·  ${week.activeDays} focus " + if (week.activeDays == 1) "day" else "days", style = MaterialTheme.typography.titleLarge)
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
                week.activeDays == 0 -> "$cue, try 10 minutes on one task. Put your phone face down."
                week.goalDays >= 5 -> "Keep this rhythm. Protect your usual time and leave room for a day off."
                week.activeDays > week.goalDays -> "$cue, split your target into two blocks. Start with 10 minutes."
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(1 to "Spark", 3 to "Aurora", 7 to "Orchid", 30 to "Orbit").forEach { (target, name) ->
                    val earned = days >= target
                    val tint = when(target) {
                        3 -> Color(0xFF79EFCA)
                        7 -> Color(0xFFF0AEFF)
                        else -> Color(0xFFFFCE83)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(48.dp).background(Brush.linearGradient(
                            if (earned) listOf(Color.White, tint, tint.copy(.7f))
                            else listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surface)
                        ), CircleShape), contentAlignment = Alignment.Center) {
                            if (earned) Icon(Icons.Outlined.EmojiEvents, "Earned", tint = Color(0xFF262332))
                            else Text("${target}d", style = MaterialTheme.typography.labelLarge)
                        }
                        Text(name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text(when {
                days < 3 -> "Aurora clock · $days of 3 focus days"
                days < 7 -> "Aurora unlocked. Orchid clock · $days of 7 focus days"
                else -> "Aurora and Orchid are yours."
            })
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
