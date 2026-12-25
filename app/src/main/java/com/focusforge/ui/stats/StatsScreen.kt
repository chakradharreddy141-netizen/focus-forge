package com.focusforge.ui.stats

import com.focusforge.ui.components.SceneHeader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeMetricTile
import com.focusforge.ui.components.ForgeSectionHeader
import com.focusforge.ui.personality.PersonalityDashboardContent
import com.focusforge.util.DeviceOptimizationHelper
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import androidx.compose.ui.platform.LocalConfiguration

@Composable
fun StatsScreen(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    onOpenRank: () -> Unit = {},
    onNavigateToBlocks: () -> Unit = {},
    onNavigateToFocus: () -> Unit = {},
    onNavigateToStreaks: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: StatsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current


    Column(modifier = Modifier.fillMaxSize()) {
        val games = com.focusforge.ui.showRanks()
        LaunchedEffect(games, selectedTab) { if (!games && selectedTab == 1) onSelect(0) }
        PrimaryTabRow(selectedTabIndex = if (!games && selectedTab == 2) 1 else selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { onSelect(0) },
                text = { Text("Week") }
            )
            if (games) Tab(selected = selectedTab == 1, onClick = { onSelect(1) }, text = { Text("World") })
            Tab(selected = selectedTab == 2, onClick = { onSelect(2) }, text = { Text("Insights") })
        }
        if (selectedTab == 1 && games) {
            FocusWorld(state, onNavigateToFocus, onNavigateToStreaks, onOpenRank)
            return@Column
        }
        if (selectedTab == 2) {
            PersonalityDashboardContent(
                onNavigateToBlocks = onNavigateToBlocks,
                onNavigateToFocus = onNavigateToFocus,
                onNavigateToStreaks = onNavigateToStreaks,
                onNavigateToSettings = onNavigateToSettings
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SceneHeader("Journey",
                    "${state.todayBlockedCount} blocked today",
                    Modifier.fillMaxWidth()) {
                    IconButton(onClick = { viewModel.syncUsage() }, enabled = !state.isSyncing) {
                        if (state.isSyncing) CircularProgressIndicator(Modifier.size(20.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                        else Icon(Icons.Outlined.Refresh, "Refresh usage")
                    }
                }
            }
            item { com.focusforge.ui.PracticeSummary(state, onNavigateToBlocks, onNavigateToFocus, { onSelect(2) }) }
            if (!state.blockingGoal || state.totalFocusMinutes > 0) {
                item { com.focusforge.ui.Practice(state) }
                item { com.focusforge.ui.WeeklyCard(state, onNavigateToBlocks) }
            }
            if (!state.blockingGoal) item { PatternCard(state.patterns, onNavigateToBlocks) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onNavigateToStreaks, modifier = Modifier.weight(1f)) { Text("Habits") }
                    if (com.focusforge.ui.showRanks()) OutlinedButton(onClick = onOpenRank, modifier = Modifier.weight(1f)) { Text("Rank & XP") }
                }
            }
            if (!state.hasUsagePermission) {
                item {
                    ForgeCard(
                        onClick = { DeviceOptimizationHelper.openUsageAccessSettings(context) },
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.BarChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("See time by app", fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Allow usage access for a weekly breakdown. Focus sessions are tracked separately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Today", glyph = Icons.Outlined.PhoneAndroid,
                        value = if (state.hasUsagePermission) formatMinutes(state.todayTotalMinutes) else "Off",
                        detail = if (state.hasUsagePermission) "7d avg ${formatMinutes(state.weekTotalMinutes / 7)}" else "Set up",
                        onClick = if (state.hasUsagePermission) null else ({ DeviceOptimizationHelper.openUsageAccessSettings(context) })
                    )
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Blocked", glyph = Icons.Outlined.Shield,
                        value = "${state.todayBlockedCount}",
                        detail = "${state.weekBlockedCount} this week",
                        onClick = onNavigateToBlocks
                    )
                    ForgeMetricTile(
                        modifier = Modifier.weight(1f),
                        label = "Focus total", glyph = Icons.Outlined.Timer,
                        value = formatMinutes(state.totalFocusMinutes),
                        detail = if (state.focusSessions.size == 1) "1 session" else "${state.focusSessions.size} sessions",
                        valueColor = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToFocus
                    )
                }
            }

            if (state.hasUsagePermission) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ForgeSectionHeader(title = "Weekly screen time")
                    WeeklyBarChart(summary = state.weekSummary)
                }
            }

            if (!state.blockingGoal && !state.hasUsagePermission && state.focusSessions.isEmpty()) {
                item {
                    ForgeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Your first session", style = MaterialTheme.typography.titleLarge)
                            Text("Finish a timer to see your focus time here. No extra permissions needed.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = onNavigateToFocus) { Text("Choose a timer") }
                        }
                    }
                }
            }

            if (state.todayLogs.isNotEmpty()) {
                item { ForgeSectionHeader(title = "Today by app") }
                items(state.todayLogs.take(15), key = { it.id }) { log ->
                    AppUsageRow(log)
                }
            }

            if (state.journalEntries.isNotEmpty()) {
                item { ForgeSectionHeader(title = "Unlock journal") }
                items(state.journalEntries.take(15), key = { it.id }) { entry ->
                    val timeStr = entry.timestamp
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))
                    ForgeCard(cornerRadius = 12.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.reason, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${entry.mood.name.lowercase().replaceFirstChar { it.uppercase() }} · ${entry.packageName} · $timeStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.deleteJournalEntry(entry) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyBarChart(summary: List<DaySummary>) {
    val maxMinutes = (summary.maxOfOrNull { it.totalMinutes } ?: 1).coerceAtLeast(1)
    val barDefault = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    val barHighlight = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    ForgeCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                summary.forEachIndexed { idx, day ->
                    val fraction = day.totalMinutes.toFloat() / maxMinutes.toFloat()
                    val isToday = idx == summary.lastIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (day.totalMinutes > 0) "${day.totalMinutes}m" else "",
                            style = TextStyle(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Canvas(
                            modifier = Modifier
                                .width(22.dp)
                                .weight(1f)
                        ) {
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, size.height * 0.5f),
                                end = Offset(size.width, size.height * 0.5f),
                                strokeWidth = 1f
                            )
                            val barHeight = size.height * fraction
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, 0f),
                                size = Size(size.width, size.height),
                                cornerRadius = CornerRadius(6f)
                            )
                            if (barHeight > 0f) {
                                drawRoundRect(
                                    color = if (isToday) barHighlight else barDefault,
                                    topLeft = Offset(0f, size.height - barHeight),
                                    size = Size(size.width, barHeight),
                                    cornerRadius = CornerRadius(6f)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                summary.forEach { day ->
                    Text(
                        text = day.date.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, LocalConfiguration.current.locales[0]),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun AppUsageRow(log: com.focusforge.domain.model.UsageLog) {
    val totalMinutes = log.totalMinutes.coerceAtLeast(0)

    ForgeCard(cornerRadius = 12.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(log.appName, fontWeight = FontWeight.Medium)
                Text(
                    text = formatMinutes(totalMinutes),
                    style = TextStyle(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            LinearProgressIndicator(
                progress = { (totalMinutes.toFloat() / 120f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = "${log.openCount} opens · ${log.blockedCount} gated",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    else -> "${minutes / 60}h ${minutes % 60}m"
}
