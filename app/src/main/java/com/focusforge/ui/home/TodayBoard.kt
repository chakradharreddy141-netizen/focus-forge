package com.focusforge.ui.home

import androidx.core.content.edit
import com.focusforge.ui.practiceWeek
import com.focusforge.ui.ruleChecks
import com.focusforge.ui.label
import com.focusforge.domain.analytics.Evidence
import com.focusforge.ui.personality.choicePlan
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
import androidx.compose.ui.unit.sp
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
        prefs.edit { putLong("lastRecap", state.lastSessionId) }
    }
    LaunchedEffect(state.isFocusActive) {
        if (state.isFocusActive) minutes = 0
    }
    AnimatedVisibility(minutes > 0) {
        val left = goal - state.todayFocusMinutes
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("  ${if (minutes > 0) minutes else state.lastSessionMinutes} min completed", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                IconButton(onClick = { minutes = 0 }) {
                    Icon(Icons.Outlined.Close, "Dismiss recap", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Text(if (left <= 0) "Daily goal reached. Give your eyes a break."
                 else "$left min to your goal. Take a short walk before the next round.",
                 color = MaterialTheme.colorScheme.onPrimaryContainer)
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
internal fun TodayBoard(state: HomeUiState, plan: DailyPlan, stats: () -> Unit, rank: () -> Unit, insights: () -> Unit, world: () -> Unit) {
    val protect = plan.protectFirst(state.activeRuleCount > 0)
    val prefs = LocalContext.current.getSharedPreferences("quick-study", 0)
    val colors = MaterialTheme.colorScheme
    val dates = (6L downTo 0L).map { state.today.minusDays(it) }
    val kept = com.focusforge.ui.reportDays(prefs).intersect(dates.toSet())
    val exits = state.events.filter { it.eventType == com.focusforge.domain.model.BehaviorEventType.URGE_RESISTED }
        .mapTo(mutableSetOf()) { it.timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
    val practiced = dates.filter { it in kept || it in exits || (state.week[it] ?: 0) >= 10 }
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).clickable(onClick = stats)
            .padding(horizontal = 4.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("LAST SEVEN DAYS", style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.4.sp, color = colors.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(when {
                    !protect -> "${dates.sumOf { state.week[it] ?: 0 }} min focused"
                    kept.isNotEmpty() -> "Plan kept on ${kept.size} " + if (kept.size == 1) "day" else "days"
                    practiced.isNotEmpty() -> "Practice on ${practiced.size} of 7 days"
                    else -> "Check in with your plan"
                }, Modifier.weight(1f), fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    fontSize = 24.sp, lineHeight = 29.sp)
                Icon(Icons.Outlined.ChevronRight, "Open week", tint = colors.primary)
            }
            if (protect) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dates.forEach { day ->
                    val active = day in practiced
                    val height by animateFloatAsState(if (active) 13f else 4f, spring(.78f), label = "Week")
                    Column(Modifier.weight(1f).height(41.dp), verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (active) colors.primary else colors.onSurface.copy(.15f)))
                        Text(if (day == state.today) "Now" else day.dayOfWeek.name.take(2),
                            Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelSmall,
                            color = if (active) colors.primary else colors.onSurfaceVariant)
                    }
                }
            }
            val week = androidx.compose.ui.platform.LocalContext.current.practiceWeek()
            if (week != null && state.today in week.start..week.end) {
                Text("This week · ${week.score(state.today, state.week)} of ${week.days} days at ${week.minutes} min",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (!protect && state.totalCompletedFocusMinutes > 0) WeekChart(state.today, state.week, plan.goal)
            if (state.hasUsagePermission) {
                Text("${state.todayScreenTimeMinutes} min on screen today", style = MaterialTheme.typography.bodySmall)
            }
            if (com.focusforge.ui.showRanks()) {
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = rank, modifier = Modifier.tactile()) {
                        Text("${state.rank.currentRank.displayTitle}  ·  ${state.rank.totalXp} XP")
                    }
                    TextButton(onClick = world, modifier = Modifier.tactile()) {
                        Text(if (state.medalDays > 0) "Forest  ·  ${state.medalDays} " +
                            if (state.medalDays == 1) "day" else "days" else "My forest")
                    }
                }
            }
            if (!state.acceptsPasses) return@Column
            HorizontalDivider()
            val pause = LocalContext.current.choicePlan()?.takeIf { state.today in it.start..it.end }
            if (pause == null && state.events.count { it.eventType == com.focusforge.domain.model.BehaviorEventType.APP_UNLOCKED } < 2) return@Column
            Row(Modifier.fillMaxWidth().clickable(onClick = insights).heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Timelapse, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(if (pause == null) "Make next week easier" else "Pause plan · ${pause.label}",
                        fontWeight = FontWeight.SemiBold)
                    Text(pause?.response?.action ?: "Choose what to do when a block appears.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Outlined.ChevronRight, "Open Insights")
            }
        }
    }
}

@Composable
internal fun ShieldSummary(state: HomeUiState, protection: Protection, open: () -> Unit) {
    val checks = ruleChecks(state.rules)
    val problem = checks.values.firstOrNull { it.status(System.currentTimeMillis()) in setOf(Evidence.UNAVAILABLE, Evidence.FAILED) }
    ForgeCard(onClick = open) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(if (problem != null) "${problem.rule.appName} · ${problem.status(System.currentTimeMillis()).label}"
                    else if (state.activeRuleCount == 0) "Choose what to block" else protection.title,
                    fontWeight = FontWeight.SemiBold)
                Text(if (problem != null) "Review your saved rules"
                    else if (state.activeRuleCount == 0) "Block Shorts, Reels, an app or a website."
                    else if (protection != Protection.READY) "Review blocking permissions"
                    else "${state.activeRuleCount} enabled · ${state.todayBlockedCount} blocked today",
                    style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Outlined.ChevronRight, "Check setup in Protect")
        }
    }
}
