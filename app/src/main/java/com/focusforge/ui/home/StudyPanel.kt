package com.focusforge.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.model.FocusType
import com.focusforge.service.FocusTimerService.TimerState
import kotlin.math.*

private val Mint = Color(0xFFABF0D5)
private val Night = Color(0xFF0A2728)

/** The sun travels from the high ridge to the horizon as the session progresses. */
@Composable
internal fun Horizon(modifier: Modifier, progress: Float = 0f) {
    val position by animateFloatAsState(progress.coerceIn(0f, 1f), tween(820), label = "Sun position")
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(listOf(Color(0xFF10272E), Color(0xFF32655F), Color(0xFFF3B87D)),
            Offset(w * .32f, 0f), Offset(w, h * .94f)))
        val center = Offset(w * .782f, h * (.31f + position * .29f))
        val radius = min(w * .08f, h * .17f)
        drawCircle(Brush.radialGradient(listOf(Color(0x55FFDB93), Color.Transparent), center, radius * 3f), radius * 3f, center)
        for (ring in 2..4) drawCircle(Color.White.copy(alpha = .14f), radius * ring, center, style = Stroke(.7.dp.toPx()))
        drawCircle(Color(0xFFFFDF98), radius, center)
        listOf(0xFF658E79, 0xFF497967, 0xFF275854, 0xFF123F3D, 0xFF092F30).forEachIndexed { layer, color ->
            val ridge = Path().apply {
                moveTo(0f, h)
                for (index in 0..180) {
                    val x = index / 180f
                    val y = .57f + layer * .087f + .075f * sin(x * 7f + layer * 1.6f) +
                        .021f * cos(x * 23f + layer) + .007f * sin(index * 1.7f + layer) - x * .08f
                    lineTo(x * w, h * y)
                }
                lineTo(w,h)
                close()
            }
            drawPath(ridge, Color(color))
        }
        drawRect(Brush.horizontalGradient(listOf(Color(0xEF0A2529), Color(0xB40A2529), Color.Transparent), endX = w * .77f))
    }
}

@Composable
internal fun StudyPanel(
    state: HomeUiState, viewModel: HomeViewModel, edit: () -> Unit, more: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("quick-study", 0) }
    var minutes by remember { mutableIntStateOf(prefs.getInt("duration", 25)) }
    val running = state.activeTimerState == TimerState.RUNNING
    val active = running || state.activeTimerState == TimerState.PAUSED
    val elapsed = state.activeElapsedMs
    val progress = if (!active || state.activeTotalMs <= 0) 0f else elapsed.toFloat() / state.activeTotalMs
    val seconds = when {
        !active -> minutes * 60L
        state.activeFocusType == FocusType.STOPWATCH -> elapsed / 1000
        else -> (state.activeRemainingMs.coerceAtLeast(0) + 999) / 1000
    }
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Night)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 164.dp)) {
            Horizon(Modifier.matchParentSize(), progress)
            Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
                Text(when {
                    running -> "IN SESSION"
                    active -> "PAUSED"
                    state.activeTimerState == TimerState.FINISHED -> "SESSION COMPLETE"
                    else -> "STUDY TIMER"
                }, color = Mint, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text("%02d:%02d".format(seconds / 60, seconds % 60), color = Color.White,
                    fontWeight = FontWeight.Medium, fontSize = if (seconds >= 6000) 43.sp else 54.sp,
                    letterSpacing = (-2).sp, lineHeight = 65.sp, maxLines = 1)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = edit)
                    .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Edit, null, tint = Mint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(state.todayIntention.ifBlank { "Set an intention" }, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (choice in listOf(15,25,50)) {
                        val selected = minutes == choice
                        val bg by animateColorAsState(if (selected) Color(0xFF355D53) else Color.Transparent, label = "Duration")
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(bg)
                            .semantics { this.selected = selected }
                            .clickable(role = Role.Button) {
                                minutes = choice
                                prefs.edit().putInt("duration", choice).apply()
                            }.heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                            Text("$choice min", color = if (selected) Mint else Color(0xFFBED5D1),
                                fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    IconButton(onClick = more) { Icon(Icons.Outlined.Tune, "Timer settings and plans", tint = Mint) }
                }
            } else {
                if (state.activeTotalMs > 0L) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
                    color = Mint, trackColor = Color(0xFF355D53), modifier = Modifier.fillMaxWidth())
                Text(state.activePlanTitle ?: state.activeFocusType.name.lowercase().replaceFirstChar { it.uppercase() },
                    color = Mint, style = MaterialTheme.typography.labelLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    when {
                        running -> viewModel.pauseActiveFocus()
                        active -> viewModel.resumeActiveFocus()
                        else -> failed = !viewModel.startStudy(minutes)
                    }
                }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Night),
                    contentPadding = PaddingValues(10.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (running) "Pause" else if (active) "Resume" else "Start studying", fontWeight = FontWeight.Bold)
                }
                if (active) {
                    TextButton(onClick = viewModel::finishEarlyActiveFocus) { Text("Done", color = Mint) }
                    IconButton(onClick = viewModel::stopActiveFocus) { Icon(Icons.Outlined.Stop, "Stop without saving", tint = Color.White) }
                }
            }
            if (failed && !active) Text("Timer couldn’t start. Open timer settings and retry.", color = Color.White)
        }
    }
}
