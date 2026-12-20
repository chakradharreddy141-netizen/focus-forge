package com.focusforge.ui.home

import com.focusforge.ui.dailyPlan

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeSectionHeader
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.focusforge.util.DeviceOptimizationHelper

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit = {},
    onNavigateToBlocks: () -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onNavigateToStats: () -> Unit = {},
    onNavigateToWorld: () -> Unit = {},
    onNavigateToPersonality: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var plan by remember { mutableStateOf(context.dailyPlan()) }
    var editingPlan by remember { mutableStateOf(false) }
    if (editingPlan) com.focusforge.ui.PlanDialog({ editingPlan = false }) {
        plan = it
        editingPlan = false
    }
    com.focusforge.ui.Promotion(state)
    var hasAccess by remember { mutableStateOf(DeviceOptimizationHelper.isAccessibilityEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(DeviceOptimizationHelper.canDrawOverlays(context)) }
    LifecycleResumeEffect(state.isServiceRunning) {
        hasAccess = DeviceOptimizationHelper.isAccessibilityEnabled(context)
        hasOverlay = DeviceOptimizationHelper.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    var showIntentionDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(when {
                        state.isFocusActive -> "In focus"
                        state.todayFocusMinutes >= plan.goal -> "Goal reached"
                        else -> when (java.time.LocalTime.now().hour) {
                            in 5..11 -> "Good morning"
                            in 12..16 -> "Good afternoon"
                            in 17..21 -> "Good evening"
                            else -> "Tonight"
                        }
                    }, fontSize = 23.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = { editingPlan = true }) { Text("My plan") }
                FilledTonalIconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        item {
            Column {
                SessionReceipt(state, plan.goal)
                StudyPanel(state, viewModel, plan, edit = { showIntentionDialog = true }, more = onNavigateToFocus)
            }
        }
        val protection = protectionState(hasAccess, state.isServiceRunning, hasOverlay, state.activeRuleCount)
        val needsSetup = state.activeRuleCount > 0 && protection != Protection.READY
        if (needsSetup && !state.isFocusActive) item(key = "setup") {
            ShieldSummary(state, protection, onNavigateToBlocks)
        }
        item(key = "today") { TodayBoard(state, plan, onNavigateToStats, onNavigateToPersonality) }
        if (!needsSetup || state.isFocusActive) item(key = "protection") {
            ShieldSummary(state, protection, onNavigateToBlocks)
        }

        item {
            ForgeCard(onClick = onNavigateToWorld) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.focusforge.ui.Medal(when { state.medalDays < 3 -> 1; state.medalDays < 7 -> 3
                        state.medalDays < 30 -> 7; else -> 30 }, state.medalDays, true)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(com.focusforge.domain.analytics.forestStage(state.medalDays), fontWeight = FontWeight.Bold)
                        Text("Your world · ${state.medalDays} qualifying " + if (state.medalDays == 1) "day" else "days", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Outlined.ChevronRight, "Open Progress")
                }
            }
        }
        if (state.activeStreaks.isNotEmpty()) {
            item { ForgeSectionHeader(title = "Daily habits") }
            items(state.activeStreaks.take(3), key = { it.id }) { streak ->
                CalmRhythmRow(streak)
            }
        }

        if (state.topBlockedApps.isNotEmpty()) {
            item {
                ForgeSectionHeader(
                    title = "Most blocked today",
                    action = {
                        TextButton(onClick = onNavigateToBlocks) { Text("Edit rules") }
                    }
                )
            }
            items(state.topBlockedApps, key = { it.id }) { log ->
                BlockedAppRow(log)
            }
        }
    }

    if (showIntentionDialog) {
        var draft by remember(state.todayIntention) { mutableStateOf(state.todayIntention) }
        AlertDialog(
            onDismissRequest = { showIntentionDialog = false },
            title = { Text("Today's intention") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "What would make this session worthwhile?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Intention") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setTodayIntention(draft)
                    showIntentionDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showIntentionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CalmRhythmRow(streak: Streak) {
    ForgeCard(cornerRadius = 12.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.EventAvailable,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = streak.name, fontWeight = FontWeight.Medium)
                Text(
                    text = "Best run: ${streak.bestCount} days",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${streak.currentCount}d",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun BlockedAppRow(log: UsageLog) {
    ForgeCard(cornerRadius = 12.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = log.appName, fontWeight = FontWeight.Medium)
                Text(
                    text = "${log.totalMinutes} min · ${log.openCount} opens",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${log.blockedCount} gated",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    else -> "${minutes / 60}h ${minutes % 60}m"
}
