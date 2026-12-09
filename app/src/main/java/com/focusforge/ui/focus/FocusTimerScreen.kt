package com.focusforge.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.domain.model.FocusPlan
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.service.FocusTimerService.TimerState
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun FocusTimerScreen(viewModel: FocusTimerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openNewPlanDialog() },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add New Session") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = state.activePlanTitle ?: "Focus",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Digital Silence · Calm, intentional sessions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.activeSound != AmbientSound.NONE) {
                        AssistChip(
                            onClick = { viewModel.selectAmbientSound(AmbientSound.NONE) },
                            leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(state.activeSound.label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            item {
                FocusTypeSelector(
                    selected = state.focusType,
                    onSelect = { viewModel.setFocusType(it) },
                    enabled = state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED
                )
            }

            if (state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Session Block Intensity", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FocusBlockMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = state.quickBlockMode == mode,
                                        onClick = { viewModel.setQuickBlockMode(mode) },
                                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when (state.quickBlockMode) {
                                    FocusBlockMode.NORMAL -> "Normal: gentle 5s mindful pause without locking you out"
                                    FocusBlockMode.FOCUS -> "Focus: calm 15s shield guards your attention"
                                    FocusBlockMode.STRICT -> "Strict: zero unlock overrides until timer ends"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                TimerCircle(
                    focusType = state.focusType,
                    remainingMs = state.remainingMs,
                    elapsedMs = state.elapsedMs,
                    totalMs = state.totalMs,
                    selectedMinutes = state.selectedMinutes,
                    timerState = state.timerState
                )
            }

            if (state.timerState == TimerState.RUNNING || state.todayResistedCount > 0) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Spa,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    state.todayResistedCount > 0 -> "You're doing great · ${state.todayResistedCount} urges resisted today"
                                    state.activeShieldedPackagesCount > 0 -> "${state.activeShieldedPackagesCount} apps quietly shielded"
                                    else -> "Calm focus mode active"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if ((state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED) &&
                state.focusType != FocusType.STOPWATCH
            ) {
                item {
                    DurationPicker(selectedMinutes = state.selectedMinutes, onSelect = { viewModel.setMinutes(it) })
                }
            }

            item {
                TimerControls(
                    timerState = state.timerState,
                    onStart = { viewModel.startTimer() },
                    onPause = { viewModel.pauseTimer() },
                    onResume = { viewModel.resumeTimer() },
                    onStop = { viewModel.stopTimer() }
                )
            }

            item {
                FocusDataStreamCard(
                    points = state.dataStreamPoints,
                    blockedCount = state.todayBlockedAttempts,
                    resistedCount = state.todayResistedCount
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Next Sessions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { viewModel.openNewPlanDialog() }) { Text("+ New Routine") }
                }
            }

            if (state.plans.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Create calm distraction-free sessions for Study, Reading, or Sleep.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Reading Hours", "📖", 30, FocusBlockMode.FOCUS, AmbientSound.RAIN)
                                        },
                                        label = { Text("📖 Reading (30m)") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Project Work", "💻", 45, FocusBlockMode.STRICT, AmbientSound.BROWN_NOISE)
                                        },
                                        label = { Text("💻 Deep Work (45m)") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Meditation", "🧘", 15, FocusBlockMode.NORMAL, AmbientSound.FOCUS_DRONE)
                                        },
                                        label = { Text("🧘 Meditation (15m)") }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(state.plans, key = { it.id }) { plan ->
                    FocusPlanCard(
                        plan = plan,
                        onStart = { viewModel.startPlan(plan) },
                        onToggle = { viewModel.togglePlanEnabled(plan) },
                        onEdit = { viewModel.openEditPlanDialog(plan) },
                        onDelete = { viewModel.deletePlan(plan) }
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Guard All Configured Rules While Active", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Applies chosen block intensity to all configured apps during quick timers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.blockDistractionsDuringFocus,
                            onCheckedChange = { viewModel.setBlockDistractions(it) }
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Calm Ambient Audio", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AmbientSound.entries) { sound ->
                                FilterChip(
                                    selected = state.activeSound == sound,
                                    onClick = { viewModel.selectAmbientSound(sound) },
                                    label = { Text(sound.label) }
                                )
                            }
                        }
                        if (state.activeSound != AmbientSound.NONE) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VolumeDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                Slider(
                                    value = state.soundVolume,
                                    onValueChange = { viewModel.setSoundVolume(it) },
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (state.sessionHistory.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Sessions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                items(state.sessionHistory.take(8), key = { it.id }) { session ->
                    SessionHistoryItem(session)
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }

        if (state.showPlanDialog) {
            FocusPlanEditorDialog(
                existing = state.editingPlan,
                installedApps = state.installedApps,
                onDismiss = { viewModel.closePlanDialog() },
                onSave = { title, emoji, isPomodoro, mins, start, end, days, mode, pkgs, sound ->
                    viewModel.savePlan(
                        existing = state.editingPlan,
                        title = title,
                        emoji = emoji,
                        isPomodoro = isPomodoro,
                        durationMinutes = mins,
                        startTime = start,
                        endTime = end,
                        daysOfWeek = days,
                        blockMode = mode,
                        blockedPackages = pkgs,
                        ambientSound = sound
                    )
                }
            )
        }
    }
}

@Composable
private fun FocusDataStreamCard(
    points: List<Int>,
    blockedCount: Int,
    resistedCount: Int
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillTop = lineColor.copy(alpha = 0.28f)
    val fillBottom = lineColor.copy(alpha = 0.02f)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Data Stream Today", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "$resistedCount resisted · $blockedCount gated",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            val safePoints = if (points.size >= 2) points else listOf(0, 0, 0, 0, 0, 0, 0, 0)
            val maxVal = (safePoints.maxOrNull() ?: 1).coerceAtLeast(1)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) {
                val stepX = size.width / (safePoints.size - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()

                safePoints.forEachIndexed { idx, value ->
                    val x = idx * stepX
                    val y = size.height - (value.toFloat() / maxVal.toFloat()) * (size.height - 10.dp.toPx()) - 4.dp.toPx()
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width, size.height)
                fillPath.close()

                drawPath(path = fillPath, brush = Brush.verticalGradient(listOf(fillTop, fillBottom)))
                drawPath(path = linePath, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("12AM", "6AM", "12PM", "6PM", "Now").forEach { lbl ->
                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FocusPlanCard(
    plan: FocusPlan,
    onStart: () -> Unit,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val scheduleText = if (plan.startTime != null && plan.endTime != null) {
        val fmt = DateTimeFormatter.ofPattern("HH:mm")
        val days = if (plan.daysOfWeek.isEmpty() || plan.daysOfWeek.size == 7) "Daily"
        else plan.daysOfWeek.joinToString(" ") { it.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
        "${plan.startTime.format(fmt)} - ${plan.endTime.format(fmt)} · $days"
    } else {
        "${plan.durationMinutes}m session"
    }

    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(plan.emoji, fontSize = 26.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(plan.title, fontWeight = FontWeight.SemiBold)
                    AssistChip(
                        onClick = onEdit,
                        label = {
                            Text(
                                plan.blockMode.name.lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 10.sp
                            )
                        }
                    )
                }
                Text(
                    text = "$scheduleText · ${plan.blockedPackages.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onStart) {
                Icon(Icons.Default.PlayCircleFilled, contentDescription = "Start session", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Edit session", modifier = Modifier.size(18.dp))
            }
            if (plan.startTime != null) {
                Switch(checked = plan.isEnabled, onCheckedChange = { onToggle() })
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete session", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}
