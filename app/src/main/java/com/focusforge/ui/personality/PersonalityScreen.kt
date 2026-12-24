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
import androidx.compose.material.icons.outlined.*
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
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeMetricTile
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
                title = { Text("Your journey", fontWeight = FontWeight.Bold) },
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
                ranksOnly = true,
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
    ranksOnly: Boolean = false,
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
    var showOfflineQuestDialog by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    if (report == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (showOfflineQuestDialog) {
        OfflineQuestDialog(
            initialNote = report.todayProgressLog.offlineQuestNote,
            onDismiss = { showOfflineQuestDialog = false },
            onSave = { note ->
                viewModel.claimOfflineQuest(note)
                showOfflineQuestDialog = false
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (ranksOnly) {
            item { RankProgressHeroCard(report) }
            item {
                var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (expanded) "Hide daily milestones" else "Daily milestones & offline notes")
                }
                if (expanded) QuestsCard(
                    quests = report.dailyXp.quests,
                    offlineNote = report.todayProgressLog.offlineQuestNote,
                    onOpenOfflineQuestDialog = { showOfflineQuestDialog = true }
                )
            }
            if (report.dayHistory.isNotEmpty()) item { DayByDayHistoryCard(report.dayHistory) }
            return@LazyColumn
        }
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
            ForgeCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Analysis rhythm", fontWeight = FontWeight.Medium)
                        OutlinedButton(
                            onClick = { viewModel.refreshAnalysis() },
                            enabled = !state.isRefreshing,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh", fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.analysisCadenceDaily,
                            onClick = { viewModel.setAnalysisCadenceDaily(true) },
                            label = { Text("Daily") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !state.analysisCadenceDaily,
                            onClick = { viewModel.setAnalysisCadenceDaily(false) },
                            label = { Text("Live") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val cadenceNote = if (state.analysisCadenceDaily) {
                        if (report.isEndOfDayWindow) {
                            "Your evening summary is ready."
                        } else {
                            "Check back after 8 pm for a full day’s trends."
                        }
                    } else {
                        "Patterns update as you use your shields."
                    }
                    Text(
                        text = cadenceNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Telemetry Summary Row (Steps, Screen Time, Resistance, Rule Churn)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Steps today",
                        value = "${report.todayTotalSteps}",
                        detail = if (state.hasHealthConnectStepsPermission) {
                            "Health Connect · ${report.todayChallengeSteps} challenge"
                        } else {
                            "${report.todayChallengeSteps} challenge steps"
                        },
                        valueColor = MaterialTheme.colorScheme.primary
                    )
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Screen time",
                        value = formatMinutes(report.todayScreenTimeMinutes),
                        detail = "7d avg ${formatMinutes(report.sevenDayAvgMinutes)}"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Urge control",
                        value = if (report.resistedCountToday + report.unlockedCountToday == 0) "No attempts" else "${report.resistanceRatePercent}%",
                        detail = "${report.resistedCountToday} resisted · ${report.unlockedCountToday} opened",
                        valueColor = MaterialTheme.colorScheme.tertiary
                    )
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Rule changes",
                        value = "${report.unblockOrClearCountToday} cleared",
                        detail = "${report.blockAdditionsToday} added today"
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
        if (report.observations.isNotEmpty()) item {
            Text(
                text = "Today's Behavior Analysis",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(report.observations) { obs ->
            ObservationCard(obs)
        }

        // Personalized Habit Strategies
        if (report.remedies.isNotEmpty()) item {
            Text(
                text = "Focus Strategies & Quests",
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
                        RemedyCategory.OFFLINE -> showOfflineQuestDialog = true
                        RemedyCategory.SCHEDULE -> onNavigateToSettings()
                    }
                }
            )
        }

        // Day-by-Day Persistent Memory Logbook
        if (report.dayHistory.isNotEmpty()) {
            item {
                DayByDayHistoryCard(history = report.dayHistory)
            }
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
private fun ObservationCard(obs: BehaviorObservation) {
    ForgeCard(
        containerColor = if (obs.isWarning)
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (obs.isWarning) Icons.Outlined.Info else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = if (obs.isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(obs.title, fontWeight = FontWeight.Medium)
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
        RemedyCategory.OFFLINE -> "Log Offline Quest (+10 XP)"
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
