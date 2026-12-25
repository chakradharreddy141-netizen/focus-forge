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

    var reveal by remember { mutableStateOf(false) }
    var showOfflineQuestDialog by remember { mutableStateOf(false) }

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

    val reviewing = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("quick-study", 0).contains("studyStart")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (ranksOnly) {
            item { RankProgressHeroCard(report, state.protectionFirst) }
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
            item { state.record?.let { PracticeLedger(it) } }
            if (report.dayHistory.isNotEmpty()) item { DayByDayHistoryCard(report.dayHistory) }
            return@LazyColumn
        }
        if (reviewing) item("review") { MonthReview(report.date, state.windowEvents) }
        item("choices") { state.review?.let { ChoicePanel(it, report.date, onNavigateToBlocks, state.windowEvents, state.redirectsOnly) } }
        if (!reviewing) item("review") { MonthReview(report.date, state.windowEvents) }
        item { HorizontalDivider() }
        item {
            var details by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { details = !details }) { Text(if (details) "Hide details" else "Today’s details & refresh") }
            if (details) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hasUsage = com.focusforge.util.DeviceOptimizationHelper.hasUsageStatsPermission(
                        androidx.compose.ui.platform.LocalContext.current)
                    Text("Focus · ${report.focusMinutesToday} min")
                    if (hasUsage) Text("Screen time · ${formatMinutes(report.todayScreenTimeMinutes)}")
                    if (report.todayTotalSteps > 0) Text("Steps · ${report.todayTotalSteps}")
                    Text("Rules · ${report.blockAdditionsToday} added, ${report.unblockOrClearCountToday} removed or disabled")
                    if (report.moodBreakdown.isNotEmpty()) Text("Journal · " +
                        report.moodBreakdown.entries.joinToString { "${it.key.name.lowercase()} (${it.value})" })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.refreshAnalysis() }, enabled = !state.isRefreshing) { Text("Refresh") }
                        TextButton(onClick = onNavigateToSettings) { Text("Permissions") }
                    }
                }
            }
        }
        if (state.recentEvents.isNotEmpty()) item {
            TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide activity" else "View private activity") }
        }
        if (reveal && state.recentEvents.isNotEmpty()) {
            item {
                Text(
                    text = "Recent decisions",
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
private fun BehaviorEventRow(event: BehaviorEvent) {
    val timeStr = event.timestamp
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))

    val (label, icon, tint) = when (event.eventType) {
        BehaviorEventType.AUTO_REDIRECT -> Triple("Sent back · ${event.appName}", Icons.Default.Shield, MaterialTheme.colorScheme.primary)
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
