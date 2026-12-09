package com.focusforge.ui.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.SessionStatus
import com.focusforge.service.FocusTimerService.TimerState
import java.time.LocalTime
import java.time.format.DateTimeFormatter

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
            .size(220.dp)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 11.dp.toPx()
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
                fontSize = 44.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (timerState == TimerState.RUNNING && focusType != FocusType.STOPWATCH) {
                val endsAt = LocalTime.now().plusSeconds(remainingMs / 1000L)
                Text(
                    text = "Ends at ${endsAt.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (timerState == TimerState.PAUSED) {
                Text("PAUSED", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            } else if (timerState == TimerState.FINISHED) {
                Text("COMPLETE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun DurationPicker(selectedMinutes: Int, onSelect: (Int) -> Unit) {
    val presets = listOf(5, 10, 15, 25, 30, 45, 60, 90, 120)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Duration", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(6.dp))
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
                        .height(50.dp)
                        .fillMaxWidth(0.65f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Session", fontWeight = FontWeight.SemiBold)
                }
            }
            TimerState.RUNNING -> {
                OutlinedButton(onClick = onPause, modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Default.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pause")
                }
                FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier.height(50.dp),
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
                FilledTonalButton(onClick = onResume, modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Resume")
                }
                OutlinedButton(onClick = onStop, modifier = Modifier.height(50.dp)) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop")
                }
            }
        }
    }
}

@Composable
fun SessionHistoryItem(session: FocusSession) {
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
