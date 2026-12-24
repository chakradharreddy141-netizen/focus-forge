package com.focusforge.ui.home

import com.focusforge.ui.components.tactile
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.model.FocusType
import com.focusforge.service.FocusTimerService.TimerState
import kotlin.math.*

@Composable
internal fun StudyPanel(
    state: HomeUiState, viewModel: HomeViewModel, plan: com.focusforge.ui.DailyPlan, edit: () -> Unit, more: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("quick-study", 0) }
    var minutes by remember(plan) { mutableIntStateOf(prefs.getInt("duration", 10)) }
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
    val colors = MaterialTheme.colorScheme
    var confirmStop by remember { mutableStateOf(false) }
    if (active && confirmStop) AlertDialog(
        onDismissRequest = { confirmStop = false },
        title = { Text("Discard this session?") },
        text = { Text("Use Done to save the time you spent focusing.") },
        confirmButton = { TextButton(onClick = {
            confirmStop = false
            viewModel.stopActiveFocus()
        }) { Text("Discard", color = colors.error) } },
        dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Keep session") } }
    )
    LaunchedEffect(active) { if (!active) confirmStop = false }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = edit)
            .heightIn(min = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(state.todayIntention.ifBlank { if (active) "Add a task" else "What’s your task?" },
                style = MaterialTheme.typography.headlineSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Outlined.Edit, "Edit task", tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        if (!active && plan.trigger != null && state.todayIntention.isBlank()) {
            Text(plan.trigger.action, style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = colors.onSurfaceVariant)
        }
        val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700
        val diameter = if (compact) 212.dp else if (active) 296.dp else 254.dp
        val dial by animateFloatAsState(
            if (active) progress.coerceIn(0f,1f) else minutes / 60f,
            tween(450), label = "Minute hand")
        Box(Modifier.padding(vertical = 8.dp).widthIn(max = diameter).fillMaxWidth().aspectRatio(1f),
            contentAlignment = Alignment.Center) {
            val world = com.focusforge.ui.stats.Habitat.entries.firstOrNull {
                it.name == prefs.getString("habitat", null)
            } ?: when (java.time.LocalTime.now().hour) {
                in 6..15 -> com.focusforge.ui.stats.Habitat.RIDGE
                in 16..18 -> com.focusforge.ui.stats.Habitat.COAST
                else -> com.focusforge.ui.stats.Habitat.MOON
            }
            Box(Modifier.matchParentSize().padding(19.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                com.focusforge.ui.stats.Landscape(world, state.medalDays, Modifier.matchParentSize(), progress)
                Box(Modifier.matchParentSize().background(Color(0x80081723)))
            }
            Canvas(Modifier.matchParentSize()) {
                val radius = size.minDimension / 2 - 4.dp.toPx()
                fun point(fraction: Float, inset: Float): Offset {
                    val angle = fraction * 2 * PI
                    return center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * (radius - inset)
                }
                repeat(60) { i ->
                    val major = i % 5 == 0
                    drawLine(if (i < dial * 60) colors.primary else colors.onSurface.copy(if (major) .62f else .26f),
                        point(i / 60f, 0f), point(i / 60f, (if (major) 10 else 5).dp.toPx()),
                        (if (major) 2 else 1).dp.toPx(), StrokeCap.Round)
                }
                drawCircle(colors.primary, 4.dp.toPx(), point(dial, 3.dp.toPx()))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
                Text(if (running) "Focusing" else if (active) "Paused" else "Focus timer",
                    color = Color.White, fontSize = (14 / scale).sp, fontWeight = FontWeight.Medium)
                val digits = if (seconds >= 6000) 36 else if (compact) 46 else if (active) 62 else 54
                Text("%02d:%02d".format(seconds / 60, seconds % 60), color = Color.White,
                    fontSize = (digits / scale).sp, letterSpacing = (-2).sp,
                    maxLines = 1, fontWeight = FontWeight.Medium)
            }
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active) {
                val choices = listOf(10, 15, 25, 50)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(colors.surface).padding(3.dp)) {
                        val cell = maxWidth / choices.size
                        val x by animateDpAsState(cell * choices.indexOf(minutes).coerceAtLeast(0),
                            spring(.83f, 425f), label = "Duration slider")
                        Box(Modifier.offset(x=x).width(cell).height(48.dp)
                            .background(colors.primary.copy(.13f), RoundedCornerShape(16.dp))
                            .border(1.dp,colors.primary.copy(.24f),RoundedCornerShape(16.dp)))
                        Row(Modifier.fillMaxWidth()) {
                            choices.forEach { choice ->
                                val selected = choice == minutes
                                Box(Modifier.weight(1f).height(48.dp).tactile(.92f)
                                    .semantics { this.selected = selected }
                                    .clickable(role=Role.Button, onClickLabel="Set $choice minutes") {
                                        minutes = choice
                                        prefs.edit().putInt("duration",choice).apply()
                                    }, contentAlignment=Alignment.Center) {
                                    Text("${choice}m", color=if(selected) colors.primary else colors.onSurfaceVariant,
                                        fontSize=14.sp, fontWeight=if(selected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                    IconButton(onClick = more) { Icon(Icons.Outlined.Tune, "Timer settings and plans", tint = colors.primary) }
                }
            } else {
                val session = state.activePlanTitle ?: state.activeFocusType.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
                val length = if (state.activeTotalMs > 0L) " · ${state.activeTotalMs / 60000} min" else ""
                Text(session + length, modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = {
                    when {
                        running -> viewModel.pauseActiveFocus()
                        active -> viewModel.resumeActiveFocus()
                        else -> failed = !viewModel.startStudy(minutes)
                    }
                }, modifier = Modifier.weight(1f).tactile(.95f).heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(),
                    contentPadding = PaddingValues(10.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(5.dp))
                    androidx.compose.animation.AnimatedContent(
                        targetState = if (running) "Pause" else if (active) "Resume" else "Start focus",
                        label = "Timer action"
                    ) { Text(it, fontWeight = FontWeight.Bold) }
                }
                if (active) {
                    TextButton(onClick = viewModel::finishEarlyActiveFocus) { Text("Done", color = colors.primary) }
                    IconButton(onClick = { confirmStop = true }) { Icon(Icons.Outlined.Stop, "Stop without saving", tint = colors.onSurface) }
                }
            }
            if (failed && !active) Text("Timer couldn’t start. Open timer settings and retry.", color = colors.error)
        }
    }
}
