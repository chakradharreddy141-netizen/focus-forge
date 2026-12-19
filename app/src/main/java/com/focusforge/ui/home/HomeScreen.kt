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
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeMetricTile
import com.focusforge.ui.components.ForgeSectionHeader
import com.focusforge.ui.components.ForgeStatusKeycap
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
    onNavigateToPersonality: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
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
                    Text("FocusForge", fontSize = 28.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.SemiBold)
                }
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
            StudyPanel(state, viewModel, edit = { showIntentionDialog = true }, more = onNavigateToFocus)
        }
        item {
            val protection = protectionState(hasAccess, state.isServiceRunning, hasOverlay, state.activeRuleCount)
            val protectionFullyReady = protection == Protection.READY
            val statusTitle = protection.title
            val statusDetail = protection.detail
            val statusDotColor = when {
                protectionFullyReady -> MaterialTheme.colorScheme.tertiary
                state.isServiceRunning -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.error
            }

            ForgeCard(
                onClick = {
                    when {
                        !hasAccess || !state.isServiceRunning -> DeviceOptimizationHelper.openAccessibilitySettings(context)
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
                    onClick = onNavigateToFocus,
                    value = formatMinutes(state.todayFocusMinutes),
                    detail = if (state.activeRuleCount == 1) "1 block rule" else "${state.activeRuleCount} block rules",
                    valueColor = MaterialTheme.colorScheme.primary
                )
                ForgeMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "Blocked",
                    onClick = onNavigateToBlocks,
                    value = "${state.todayBlockedCount}",
                    detail = "attempts"
                )
                ForgeMetricTile(
                    modifier = Modifier.weight(1f),
                    label = "Screen time",
                    onClick = { if (state.hasUsagePermission) onNavigateToStats() else DeviceOptimizationHelper.openUsageAccessSettings(context) },
                    value = if (state.hasUsagePermission) formatMinutes(state.todayScreenTimeMinutes) else "Off",
                    detail = if (state.hasUsagePermission) "${state.todaySteps} steps" else "Set up"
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
                            text = "Daily insights",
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
