package com.focusforge.ui.home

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
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.service.FocusTimerService.TimerState
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeMetricTile
import com.focusforge.ui.components.ForgeSectionHeader
import com.focusforge.ui.components.ForgeStatusKeycap
import com.focusforge.ui.components.ForgeWorkshopCanvas
import com.focusforge.util.DeviceOptimizationHelper

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit = {},
    onNavigateToBlocks: () -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onNavigateToPersonality: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hasOverlay = remember(state.isServiceRunning) { DeviceOptimizationHelper.canDrawOverlays(context) }
    var showIntentionDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Quiet Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FocusForge",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // 2. Hero Card: Today's Intention, Active Timer Controls & Calm Workshop Bench
        item {
            val isRunningOrPaused = state.activeTimerState == TimerState.RUNNING ||
                state.activeTimerState == TimerState.PAUSED
            val sessionProgress = when {
                !isRunningOrPaused || state.activeTotalMs <= 0L -> 0f
                else -> (state.activeElapsedMs.toFloat() / state.activeTotalMs.toFloat()).coerceIn(0.02f, 1f)
            }

            ForgeCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isRunningOrPaused) {
                                    state.activePlanTitle ?: state.activeFocusType.name.lowercase().replaceFirstChar { it.uppercase() }
                                } else {
                                    "Today's intention"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (isRunningOrPaused) {
                                val displayMs = if (state.activeFocusType == FocusType.STOPWATCH) {
                                    state.activeElapsedMs
                                } else {
                                    state.activeRemainingMs
                                }
                                val totalSec = (displayMs / 1000L).coerceAtLeast(0L)
                                val min = totalSec / 60L
                                val sec = totalSec % 60L
                                Text(
                                    text = "%02d:%02d".format(min, sec),
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    color = if (state.activeTimerState == TimerState.RUNNING)
                                        MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (state.activeTimerState == TimerState.RUNNING) "Session in progress" else "Session paused",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = state.todayIntention.ifBlank { "Choose a focus" },
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (state.totalCompletedFocusMinutes > 0) {
                                        "Cumulative focus: ${formatMinutes(state.totalCompletedFocusMinutes)}"
                                    } else {
                                        "Start an intentional session when ready"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ForgeWorkshopCanvas(
                            cumulativeFocusMinutes = state.totalCompletedFocusMinutes,
                            isFocusActive = state.isFocusActive,
                            sessionProgress = sessionProgress,
                            modifier = Modifier.size(width = 104.dp, height = 88.dp)
                        )
                    }

                    // Primary + Secondary Action Row
                    if (isRunningOrPaused) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (state.activeTimerState == TimerState.RUNNING) viewModel.pauseActiveFocus()
                                    else viewModel.resumeActiveFocus()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Text(
                                    text = if (state.activeTimerState == TimerState.RUNNING) "Pause" else "Resume",
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.finishEarlyActiveFocus() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Done")
                            }
                            TextButton(
                                onClick = { viewModel.stopActiveFocus() },
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Stop")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onNavigateToFocus,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Text("Start focus", fontWeight = FontWeight.Medium)
                            }
                            OutlinedButton(
                                onClick = { showIntentionDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text(if (state.todayIntention.isBlank()) "Set intention" else "Edit")
                            }
                        }
                    }
                }
            }
        }

        // 3. Truthful Protection Status Strip
        item {
            val protectionFullyReady = state.isServiceRunning && hasOverlay
            val statusTitle = when {
                protectionFullyReady -> "Protection active"
                state.isServiceRunning && !hasOverlay -> "Overlay permission needed"
                else -> "Protection paused"
            }
            val statusDetail = when {
                protectionFullyReady ->
                    "Monitoring ${state.activeRuleCount} block rules locally on this device"
                state.isServiceRunning && !hasOverlay ->
                    "Focus timer and stats work; allow Display Over Other Apps to show shields"
                else ->
                    "Focus timer and stats work; enable Accessibility Service to guard blocked apps and sites"
            }
            val statusDotColor = when {
                protectionFullyReady -> MaterialTheme.colorScheme.tertiary
                state.isServiceRunning -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.error
            }

            ForgeCard(
                onClick = {
                    when {
                        !state.isServiceRunning -> DeviceOptimizationHelper.openAccessibilitySettings(context)
                        !hasOverlay -> DeviceOptimizationHelper.openOverlaySettings(context)
                        else -> onNavigateToBlocks()
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ForgeStatusKeycap(
                                label = statusTitle,
                                active = protectionFullyReady,
                                dotColor = statusDotColor
                            )
                        }
                        Text(
                            text = statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 4. Factual Evidence Row (numbers only, tabular numerals)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ForgeMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "Focus today",
                    value = formatMinutes(state.todayFocusMinutes),
                    detail = "${state.activeRuleCount} block rules",
                    valueColor = MaterialTheme.colorScheme.primary
                )
                ForgeMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "Blocked",
                    value = "${state.todayBlockedCount}",
                    detail = "attempts gated"
                )
                ForgeMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "Screen time",
                    value = if (state.hasUsagePermission) formatMinutes(state.todayScreenTimeMinutes) else "Off",
                    detail = if (state.hasUsagePermission) "${state.todaySteps} steps" else "Grant access"
                )
            }
        }

        // 5. Calm Behavioral Insights Shortcut (non-competitive)
        item {
            ForgeCard(onClick = onNavigateToPersonality) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily behavior notes",
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${state.archetypeTitle} · Focus score ${state.disciplineScore}/100",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (state.activeStreaks.isNotEmpty()) {
            item { ForgeSectionHeader(title = "Active rhythm") }
            items(state.activeStreaks.take(3), key = { it.id }) { streak ->
                CalmRhythmRow(streak)
            }
        }

        if (state.topBlockedApps.isNotEmpty()) {
            item {
                ForgeSectionHeader(
                    title = "Most gated today",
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
                        text = "Write one plain focus for today. Leave blank to clear.",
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
