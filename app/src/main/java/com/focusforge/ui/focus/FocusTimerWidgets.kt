package com.focusforge.ui.focus

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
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
    onFinishEarly: () -> Unit,
    onStop: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (timerState) {
            TimerState.IDLE, TimerState.FINISHED -> {
                Button(
                    onClick = onStart,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .fillMaxWidth(0.68f)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start session", fontWeight = FontWeight.Medium)
                }
            }
            TimerState.RUNNING -> {
                OutlinedButton(
                    onClick = onPause,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pause")
                }
                Button(
                    onClick = onFinishEarly,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Done")
                }
                TextButton(onClick = onStop, modifier = Modifier.height(48.dp)) {
                    Text("Reset")
                }
            }
            TimerState.PAUSED -> {
                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Resume")
                }
                OutlinedButton(
                    onClick = onFinishEarly,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Done")
                }
                TextButton(onClick = onStop, modifier = Modifier.height(48.dp)) {
                    Text("Reset")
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
                },
                fontWeight = FontWeight.Medium
            )
        },
        supportingContent = {
            val targetLabel = if (session.type == FocusType.STOPWATCH) "Open session" else "${session.durationMinutes}m target"
            Text("$targetLabel · ${session.completedMinutes}m completed")
        },
        leadingContent = {
            Icon(
                imageVector = when (session.status) {
                    SessionStatus.COMPLETED -> Icons.Outlined.CheckCircle
                    SessionStatus.ABANDONED -> Icons.Outlined.StopCircle
                    SessionStatus.ACTIVE -> Icons.Outlined.Timer
                },
                contentDescription = null,
                tint = when (session.status) {
                    SessionStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                    SessionStatus.ABANDONED -> MaterialTheme.colorScheme.onSurfaceVariant
                    SessionStatus.ACTIVE -> MaterialTheme.colorScheme.secondary
                },
                modifier = Modifier.size(18.dp)
            )
        }
    )
}
