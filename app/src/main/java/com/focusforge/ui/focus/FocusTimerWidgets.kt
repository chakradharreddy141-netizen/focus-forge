package com.focusforge.ui.focus

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.SessionStatus
import com.focusforge.service.FocusTimerService.TimerState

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
