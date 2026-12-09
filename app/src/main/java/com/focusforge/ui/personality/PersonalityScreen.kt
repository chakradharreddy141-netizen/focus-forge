package com.focusforge.ui.personality

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import com.focusforge.data.usage.HealthConnectStepSyncManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.analytics.BehaviorObservation
import com.focusforge.domain.analytics.HabitRemedy
import com.focusforge.domain.analytics.PersonalityAnalysisReport
import com.focusforge.domain.analytics.RemedyCategory
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.BehaviorEventType
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalityScreen(
    onBack: () -> Unit,
    onNavigateToBlocks: () -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onNavigateToStreaks: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: PersonalityViewModel = hiltViewModel()
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Personality Development", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshAnalysis() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Run Analysis")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PersonalityDashboardContent(
                viewModel = viewModel,
                onNavigateToBlocks = onNavigateToBlocks,
                onNavigateToFocus = onNavigateToFocus,
                onNavigateToStreaks = onNavigateToStreaks,
                onNavigateToSettings = onNavigateToSettings
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalityDashboardContent(
    viewModel: PersonalityViewModel = hiltViewModel(),
    onNavigateToBlocks: () -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onNavigateToStreaks: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val report = state.report

    val activityRecLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionState()
    }

    val healthConnectLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.refreshAnalysis()
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    if (report == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Health Connect Full-Day Step Sync Card (matches Google Fit / wearables)
        if (!state.hasHealthConnectStepsPermission &&
            state.healthConnectStatus != HealthConnectStepSyncManager.Status.UNAVAILABLE
        ) {
            item {
                val needsUpdate = state.healthConnectStatus == HealthConnectStepSyncManager.Status.PROVIDER_UPDATE_REQUIRED
                Card(
                    onClick = {
                        if (needsUpdate) {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        } else {
                            healthConnectLauncher.launch(viewModel.healthConnectStepSyncManager.requiredPermissions)
                        }
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (needsUpdate) "Install/Update Health Connect" else "Sync Full-Day Steps (Health Connect)",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Matches Google Fit & wearable step totals since midnight completely offline on-device.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
        }

        // Step Tracking Permission Card if needed on Android 10+
        if (!state.hasActivityPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            item {
                Card(
                    onClick = { activityRecLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DirectionsWalk, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Daily Step Tracking", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Allow Physical Activity access so FocusForge tracks daily steps alongside your unlock behavior.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
        }

        // Review Cadence Card (Recommended: Once a Day Evening Reflection vs Live)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Analysis Rhythm", fontWeight = FontWeight.SemiBold)
                        FilledTonalButton(
                            onClick = { viewModel.refreshAnalysis() },
                            enabled = !state.isRefreshing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Analyze Now", fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.analysisCadenceDaily,
                            onClick = { viewModel.setAnalysisCadenceDaily(true) },
                            label = { Text("Once Daily (Recommended)") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !state.analysisCadenceDaily,
                            onClick = { viewModel.setAnalysisCadenceDaily(false) },
                            label = { Text("Real-Time Updates") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val cadenceNote = if (state.analysisCadenceDaily) {
                        if (report.isEndOfDayWindow) {
                            "Evening digest ready: reviewing your full day once avoids dashboard obsession while capturing late-night habits."
                        } else {
                            "Daily Digest mode: full reflection locks in after 8:00 PM tonight (live preview shown below)."
                        }
                    } else {
                        "Live mode: scores, churn, and remedies adjust immediately on every app unlock or block toggle."
                    }
                    Text(
                        text = cadenceNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Discipline Score & Archetype Card
        item {
            DisciplineHeroCard(report = report)
        }

        // Telemetry Summary Row (Steps, Screen Time, Resistance, Rule Churn)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.DirectionsWalk,
                        title = "Steps Today",
                        value = "${report.todayTotalSteps}",
                        subtitle = if (state.hasHealthConnectStepsPermission) {
                            "Health Connect synced · ${report.todayChallengeSteps} challenge"
                        } else {
                            "${report.todayChallengeSteps} challenge steps"
                        },
                        color = Color(0xFF64FFDA)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.AccessTime,
                        title = "Screen Time",
                        value = formatMinutes(report.todayScreenTimeMinutes),
                        subtitle = "7d avg: ${formatMinutes(report.sevenDayAvgMinutes)}",
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Shield,
                        title = "Urge Control",
                        value = "${report.resistanceRatePercent}%",
                        subtitle = "${report.resistedCountToday} resisted · ${report.unlockedCountToday} opened",
                        color = Color(0xFF4ADE80)
                    )
                    MetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.SyncProblem,
                        title = "Rule Churn",
                        value = "${report.unblockOrClearCountToday} cleared",
                        subtitle = "${report.blockAdditionsToday} blocked/added today",
                        color = if (report.unblockOrClearCountToday >= 2) Color(0xFFFF6B6B) else Color(0xFFFFAB40)
                    )
                }
            }
        }

        // Moods & Stated Unlock Reasons
        if (report.moodBreakdown.isNotEmpty() || report.topReasonThemes.isNotEmpty()) {
            item {
                Card {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Why You Unlocked Apps Today", fontWeight = FontWeight.Bold)
                        if (report.moodBreakdown.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                report.moodBreakdown.entries
                                    .sortedByDescending { it.value }
                                    .forEach { (mood, count) ->
                                        AssistChip(
                                            onClick = {},
                                            label = {
                                                Text(
                                                    "${mood.name.lowercase().replaceFirstChar { it.uppercase() }} ($count)"
                                                )
                                            }
                                        )
                                    }
                            }
                        }
                        report.topReasonThemes.forEach { theme ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(theme.theme, fontWeight = FontWeight.Medium)
                                    if (theme.sampleNote.isNotBlank()) {
                                        Text(
                                            text = "e.g. \"${theme.sampleNote}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${theme.count}x",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Behavioral Diagnosis
        item {
            Text(
                text = "Today's Behavior Analysis",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(report.observations) { obs ->
            ObservationCard(obs)
        }

        // Personalized Habit Remedies
        item {
            Text(
                text = "Remedies & Action Plan",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(report.remedies) { remedy ->
            RemedyCard(
                remedy = remedy,
                onAction = {
                    when (remedy.category) {
                        RemedyCategory.LOCK, RemedyCategory.MOVEMENT -> onNavigateToBlocks()
                        RemedyCategory.FRICTION -> onNavigateToFocus()
                        RemedyCategory.MINDFULNESS -> onNavigateToStreaks()
                        RemedyCategory.SCHEDULE -> onNavigateToSettings()
                    }
                }
            )
        }

        // Recent Behavioral Activity Timeline
        if (state.recentEvents.isNotEmpty()) {
            item {
                Text(
                    text = "Behavioral Log (Unlocks, Resists & Rule Toggles)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(state.recentEvents, key = { it.id }) { ev ->
                BehaviorEventRow(ev)
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun DisciplineHeroCard(report: PersonalityAnalysisReport) {
    val scoreColor = when {
        report.disciplineScore >= 80 -> Color(0xFF4ADE80)
        report.disciplineScore >= 60 -> Color(0xFFFFAB40)
        else -> Color(0xFFFF6B6B)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PATTERN: ${report.archetypeTitle.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Discipline Score",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${report.disciplineScore}/100",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = scoreColor
                )
            }
            LinearProgressIndicator(
                progress = { report.disciplineScore / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = scoreColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = report.archetypeSummary,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Peak vulnerability window: ${report.peakTemptationWindow}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    subtitle: String,
    color: Color
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ObservationCard(obs: BehaviorObservation) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (obs.isWarning)
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (obs.isWarning) Icons.Default.Warning else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (obs.isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(obs.title, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = obs.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RemedyCard(
    remedy: HabitRemedy,
    onAction: () -> Unit
) {
    val actionLabel = when (remedy.category) {
        RemedyCategory.LOCK, RemedyCategory.MOVEMENT -> "Configure in Shields"
        RemedyCategory.FRICTION -> "Open Focus Timer"
        RemedyCategory.MINDFULNESS -> "Open Panic Rescue"
        RemedyCategory.SCHEDULE -> "Open Settings"
    }

    Card {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(remedy.title, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = remedy.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Next step: ${remedy.actionStep}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun BehaviorEventRow(event: BehaviorEvent) {
    val timeStr = event.timestamp
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))

    val (label, icon, tint) = when (event.eventType) {
        BehaviorEventType.APP_UNLOCKED -> Triple("Unlocked ${event.appName}", Icons.Default.LockOpen, Color(0xFFFFAB40))
        BehaviorEventType.URGE_RESISTED -> Triple("Resisted ${event.appName}", Icons.Default.Shield, Color(0xFF4ADE80))
        BehaviorEventType.BLOCK_ADDED -> Triple("Blocked ${event.appName}", Icons.Default.AddModerator, MaterialTheme.colorScheme.primary)
        BehaviorEventType.BLOCK_REMOVED -> Triple("Removed block on ${event.appName}", Icons.Default.DeleteSweep, Color(0xFFFF6B6B))
        BehaviorEventType.BLOCK_ENABLED -> Triple("Turned on shield for ${event.appName}", Icons.Default.Security, MaterialTheme.colorScheme.primary)
        BehaviorEventType.BLOCK_DISABLED -> Triple("Turned off shield for ${event.appName}", Icons.Default.RemoveModerator, Color(0xFFFF6B6B))
    }

    val sub = buildString {
        if (event.detail.isNotBlank()) append(event.detail)
        event.mood?.let {
            if (isNotEmpty()) append(" · ")
            append(it.name.lowercase().replaceFirstChar { c -> c.uppercase() })
        }
        if (event.stepsEarned > 0) {
            if (isNotEmpty()) append(" · ")
            append("${event.stepsEarned} steps")
        }
        if (isNotEmpty()) append(" · ")
        append(timeStr)
    }

    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
        headlineContent = { Text(label, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(sub) }
    )
}

private fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    else -> "${minutes / 60}h ${minutes % 60}m"
}
