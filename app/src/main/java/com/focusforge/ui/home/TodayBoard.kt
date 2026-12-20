package com.focusforge.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.ui.DailyPlan
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.tactile
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun SessionReceipt(state: HomeUiState, goal: Int) {
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(state.loaded, state.lastSessionId, state.today) {
        if (!state.loaded) return@LaunchedEffect
        val seen = prefs.getLong("lastRecap", state.lastSessionId)
        if (state.lastSessionMinutes == 0) minutes = 0
        else if (state.lastSessionId > seen) minutes = state.lastSessionMinutes
        prefs.edit().putLong("lastRecap", state.lastSessionId).apply()
    }
    LaunchedEffect(state.isFocusActive) {
        if (state.isFocusActive) minutes = 0
    }
    AnimatedVisibility(minutes > 0) {
        val left = goal - state.todayFocusMinutes
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(24.dp))
            .background(Color(0xFFB5F2D9)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, tint = Color(0xFF133A33))
                Text("  ${if (minutes > 0) minutes else state.lastSessionMinutes} min completed", color = Color(0xFF133A33), fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                IconButton(onClick = { minutes = 0 }) {
                    Icon(Icons.Outlined.Close, "Dismiss recap", tint = Color(0xFF133A33))
                }
            }
            Text(if (left <= 0) "Daily goal reached. Give your eyes a break."
                 else "$left min to your goal. Take a short walk before the next round.",
                 color = Color(0xFF133A33))
        }
    }
}

@Composable
internal fun WeekChart(end: LocalDate, totals: Map<LocalDate, Int>, goal: Int,
                       attempts: Map<LocalDate, Map<String, Int>>? = null) {
    var selected by remember(end) { mutableStateOf(end) }
    val dates = (6L downTo 0L).map { end.minusDays(it) }
    val peak = maxOf(goal, dates.maxOf { totals[it] ?: 0 })
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        dates.forEach { date ->
            val value = totals[date] ?: 0
            val chosen = date == selected
            val ratio by animateFloatAsState(value.toFloat() / peak, spring(.86f, 290f), label = "Day minutes")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if (chosen) colors.primary.copy(alpha = .14f) else Color.Transparent)
                .tactile(.94f).clickable { selected = date }
                .clearAndSetSemantics {
                    contentDescription = "$date, $value focus minutes"
                    this.selected = chosen
                    onClick { selected = date; true }
                }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(13.dp).height(46.dp).clip(RoundedCornerShape(8.dp))
                    .background(colors.onSurface.copy(alpha = .08f)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(if (value > 0) ratio.coerceAtLeast(.07f) else 0f)
                        .clip(RoundedCornerShape(8.dp)).background(if (value >= goal) colors.primary else colors.secondary))
                }
                Text(date.dayOfWeek.name.take(2), style = MaterialTheme.typography.labelSmall,
                    color = if (chosen) colors.primary else colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    AnimatedContent(selected, label = "Selected day") { date ->
        val top = attempts?.get(date)?.maxByOrNull { it.value }
        Column {
            Text("${date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))}  ·  ${totals[date] ?: 0} min focused",
                style = MaterialTheme.typography.labelLarge)
            if (attempts != null) Text(if (top == null) "No blocked attempts recorded."
                else "Most blocked · ${top.key} (${top.value}). Try scheduling it during your next focus block.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun TodayBoard(state: HomeUiState, plan: DailyPlan, stats: () -> Unit, rank: () -> Unit) {
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Today", style = MaterialTheme.typography.labelLarge)
                    Text("${state.todayFocusMinutes} / ${plan.goal} min", style = MaterialTheme.typography.titleLarge)
                }
                FilledTonalButton(onClick = rank, modifier = Modifier.tactile()) {
                    Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(17.dp))
                    Text("  ${state.rank.currentRank.title}")
                }
            }
            if (state.loaded && state.totalCompletedFocusMinutes == 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.focusforge.ui.Medal(1, 0, true)
                    Column(Modifier.weight(1f)) {
                        Text("Earn your first pine", fontWeight = FontWeight.SemiBold)
                        Text(if (state.isFocusActive) "Finish 10 minutes today to earn Spark. Your progress will appear here."
                            else "Pick a task and finish 10 minutes. Spark plants a pine in your timer landscape.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else WeekChart(state.today, state.week, plan.goal)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable(onClick = stats).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (state.hasUsagePermission) "${state.todayScreenTimeMinutes} min on screen" else "Weekly review",
                        fontWeight = FontWeight.SemiBold)
                    val peak = state.topBlockedApps.firstOrNull()
                    Text(when {
                        state.isFocusActive -> "In session. Keep your phone face down."
                        peak != null -> "Most blocked today · ${peak.appName} (${peak.blockedCount})"
                        state.todayFocusMinutes >= plan.goal -> "Goal reached. Make time for something offline."
                        state.totalCompletedFocusMinutes == 0 -> "See how your first week will take shape."
                        state.todayFocusMinutes == 0 -> "Start with one task for 10 minutes."
                        else -> "${plan.goal - state.todayFocusMinutes} min left. Pick up where you stopped."
                    }, style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Outlined.ChevronRight, "Open Progress")
            }
        }
    }
}

@Composable
internal fun ShieldSummary(state: HomeUiState, protection: Protection, open: () -> Unit) {
    ForgeCard(onClick = open) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(if (state.activeRuleCount == 0) "Choose distractions" else protection.title,
                    fontWeight = FontWeight.SemiBold)
                Text(if (state.activeRuleCount == 0) "Block Shorts, Reels, an app or a website."
                    else if (protection != Protection.READY) "Check permissions in Protect"
                    else "${state.activeRuleCount} enabled · ${state.todayBlockedCount} blocked today",
                    style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, "Check setup in Protect")
        }
    }
}
