package com.focusforge.ui.focus

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.SessionStatus
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.service.FocusTimerService.TimerState

@Composable
fun FocusTimerScreen(viewModel: FocusTimerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Focus",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Mode tabs
        item {
            FocusTypeSelector(
                selected = state.focusType,
                onSelect = { viewModel.setFocusType(it) },
                enabled = state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED
            )
        }

        // Circular timer dial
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

        // Duration presets (hidden for stopwatch or while running)
        if ((state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED) &&
            state.focusType != FocusType.STOPWATCH
        ) {
            item {
                DurationPicker(
                    selectedMinutes = state.selectedMinutes,
                    onSelect = { viewModel.setMinutes(it) }
                )
            }
        }

        // Play / Pause / Stop buttons
        item {
            TimerControls(
                timerState = state.timerState,
                onStart = { viewModel.startTimer() },
                onPause = { viewModel.pauseTimer() },
                onResume = { viewModel.resumeTimer() },
                onStop = { viewModel.stopTimer() }
            )
        }

        // Strict Focus Mode Toggle
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Block Distractions While Active", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Strictly blocks all configured apps with no unlock until timer ends",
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

        // Offline Ambient Sounds
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ambient Focus Sound", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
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
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.VolumeDown,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Slider(
                                value = state.soundVolume,
                                onValueChange = { viewModel.setSoundVolume(it) },
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Session history
        if (state.sessionHistory.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Sessions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(state.sessionHistory.take(10), key = { it.id }) { session ->
                SessionHistoryItem(session)
            }
        }
    }
}

@Composable
fun FocusTypeSelector(selected: FocusType, onSelect: (FocusType) -> Unit, enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FocusType.entries.forEach { type ->
            FilterChip(
                selected = selected == type,
                onClick = { if (enabled) onSelect(type) },
                label = {
                    Text(
                        when (type) {
                            FocusType.POMODORO -> "Pomodoro"
                            FocusType.TIMER -> "Timer"
                            FocusType.STOPWATCH -> "Stopwatch"
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = when (type) {
                            FocusType.POMODORO -> Icons.Default.Timer
                            FocusType.TIMER -> Icons.Default.HourglassTop
                            FocusType.STOPWATCH -> Icons.Default.Speed
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun TimerCircle(
    focusType: FocusType,
    remainingMs: Long,
    elapsedMs: Long,
    totalMs: Long,
    selectedMinutes: Int,
    timerState: TimerState
) {
    val progress = when {
        timerState == TimerState.IDLE -> 1f
        focusType == FocusType.STOPWATCH -> ((elapsedMs % 60_000L) / 60_000f)
        totalMs > 0 -> (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
        else -> 1f
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(250),
        label = "timerProgress"
    )

    Box(
        modifier = Modifier
            .size(240.dp)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 12.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            drawArc(
                color = primaryColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val displayMs = when {
                timerState == TimerState.IDLE -> selectedMinutes * 60_000L
                focusType == FocusType.STOPWATCH -> elapsedMs
                else -> remainingMs
            }
            Text(
                text = formatTimerDisplay(displayMs),
                fontSize = 46.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (timerState == TimerState.PAUSED) {
                Text(
                    text = "PAUSED",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (timerState == TimerState.FINISHED) {
                Text(
                    text = "COMPLETE",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun DurationPicker(selectedMinutes: Int, onSelect: (Int) -> Unit) {
    val presets = listOf(5, 10, 15, 25, 30, 45, 60, 90, 120)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Duration",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(presets) { minutes ->
                FilterChip(
                    selected = selectedMinutes == minutes,
                    onClick = { onSelect(minutes) },
                    label = {
                        Text(
                            if (minutes < 60) "${minutes}m"
                            else "${minutes / 60}h${if (minutes % 60 > 0) " ${minutes % 60}m" else ""}"
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun TimerControls(
    timerState: TimerState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (timerState) {
            TimerState.IDLE, TimerState.FINISHED -> {
                FilledTonalButton(
                    onClick = onStart,
                    modifier = Modifier
                        .height(54.dp)
                        .fillMaxWidth(0.65f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Focus", fontWeight = FontWeight.SemiBold)
                }
            }
            TimerState.RUNNING -> {
                OutlinedButton(onClick = onPause, modifier = Modifier.height(54.dp)) {
                    Icon(Icons.Default.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pause")
                }
                FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier.height(54.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop")
                }
            }
            TimerState.PAUSED -> {
                FilledTonalButton(onClick = onResume, modifier = Modifier.height(54.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Resume")
                }
                OutlinedButton(onClick = onStop, modifier = Modifier.height(54.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop")
                }
            }
        }
    }
}

@Composable
fun SessionHistoryItem(session: com.focusforge.domain.model.FocusSession) {
    ListItem(
        headlineContent = {
            Text(
                when (session.type) {
                    FocusType.POMODORO -> "Pomodoro"
                    FocusType.TIMER -> "Timer"
                    FocusType.STOPWATCH -> "Stopwatch"
                }
            )
        },
        supportingContent = {
            val targetLabel = if (session.type == FocusType.STOPWATCH) "Open session" else "${session.durationMinutes}m goal"
            Text("$targetLabel · ${session.completedMinutes}m completed")
        },
        leadingContent = {
            Icon(
                imageVector = when (session.status) {
                    SessionStatus.COMPLETED -> Icons.Default.CheckCircle
                    SessionStatus.ABANDONED -> Icons.Default.Cancel
                    SessionStatus.ACTIVE -> Icons.Default.Timer
                },
                contentDescription = null,
                tint = when (session.status) {
                    SessionStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                    SessionStatus.ABANDONED -> MaterialTheme.colorScheme.error
                    SessionStatus.ACTIVE -> MaterialTheme.colorScheme.tertiary
                }
            )
        }
    )
}

private fun formatTimerDisplay(ms: Long): String {
    val totalSec = ms / 1000
    val hrs = totalSec / 3600
    val min = (totalSec % 3600) / 60
    val sec = totalSec % 60
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, min, sec) else "%02d:%02d".format(min, sec)
}
