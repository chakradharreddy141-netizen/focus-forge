package com.focusforge.ui.home

import com.focusforge.ui.appliesAt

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
        text = { Text(if (elapsed < 60000) "A full minute is needed to save this session." else "Use Done to save the time you spent focusing.") },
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
        if (!active) {
            var hour by remember { mutableIntStateOf(java.time.LocalTime.now().hour) }
            LaunchedEffect(Unit) {
                while (true) {
                    hour = java.time.LocalTime.now().hour
                    kotlinx.coroutines.delay(60_000)
                }
            }
            val hint = when {
                plan.cue != "Anytime" -> "${plan.cue} · ${plan.goal} min goal"
                state.todayIntention.isBlank() && plan.trigger?.appliesAt(hour) == true -> plan.trigger.action
                else -> null
            }
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = colors.onSurfaceVariant)
        }
        val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700
        val gap = remember(state.today, state.week) {
            com.focusforge.domain.analytics.returnGap(state.today, state.week)
        }
        val dial by animateFloatAsState(
            if (active) progress.coerceIn(0f,1f) else minutes / 60f, tween(450), label = "Minute hand")
        Box(Modifier.padding(vertical = 8.dp).fillMaxWidth()
            .height(if (compact) 176.dp else if (active) 260.dp else 210.dp)
            .clip(RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            val world = com.focusforge.ui.stats.Habitat.entries.firstOrNull {
                it.name == prefs.getString("habitat", null)
            } ?: when (java.time.LocalTime.now().hour) {
                in 6..15 -> com.focusforge.ui.stats.Habitat.RIDGE
                in 16..18 -> com.focusforge.ui.stats.Habitat.COAST
                else -> com.focusforge.ui.stats.Habitat.MOON
            }
            com.focusforge.ui.stats.Landscape(world, state.medalDays, Modifier.matchParentSize(), progress)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(Color(0x8C07111F), Color(0x1407111F), Color(0xDE07111F)))))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(when {
                    running -> "FOCUSING"
                    active -> "PAUSED"
                    else -> "${state.todayFocusMinutes} / ${plan.goal} MIN TODAY"
                }, color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, fontSize = 12.sp)
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Flap(seconds / 60, compact)
                    Text(":", Modifier.padding(horizontal = 6.dp), color = Color.White, fontSize = 32.sp)
                    Flap(seconds % 60, compact)
                }
                Canvas(Modifier.fillMaxWidth(.80f).height(14.dp)) {
                    repeat(61) { i ->
                        val x = size.width * i / 60
                        drawLine(if (i <= dial * 60) Color(0xFFFFC181) else Color.White.copy(.48f),
                            Offset(x, size.height), Offset(x, size.height * if (i % 5 == 0) .1f else .58f),
                            1.6.dp.toPx(), StrokeCap.Round)
                    }
                }
            }
        }
        if (!active && gap != null && state.todayFocusMinutes == 0) {
            TextButton(onClick = { failed = !viewModel.startStudy(5) }) {
                Text("Back after $gap days · Start with 5 min")
            }
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active) {
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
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
                                        if (!selected) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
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
                    if (elapsed >= 60_000L) TextButton(onClick = viewModel::finishEarlyActiveFocus) { Text("Done", color = colors.primary) }
                    IconButton(onClick = { confirmStop = true }) { Icon(Icons.Outlined.Stop, "Stop without saving", tint = colors.onSurface) }
                }
            }
            if (active) {
                Text(if (elapsed < 60000L) "Finish and save after the first minute."
                    else "Done saves ${elapsed / 60000} " + if (elapsed < 120000) "minute." else "minutes.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
                TextButton(more, Modifier.align(Alignment.CenterHorizontally)) { Text("Clock & field recordings") }
            }
            if (failed && !active) Text("Timer couldn’t start. Open timer settings and retry.", color = colors.error)
        }
    }
}

@Composable
private fun Flap(value: Long, compact: Boolean) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Box(Modifier.size(if (compact) 94.dp else 108.dp, if (compact) 84.dp else 104.dp)
        .clip(RoundedCornerShape(13.dp)).background(Brush.verticalGradient(listOf(
            Color(0xF42E3037), Color(0xFA14151B)))), contentAlignment = Alignment.Center) {
        val turn = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(value) {
            turn.snapTo(-52f)
            turn.animateTo(0f, tween(240))
        }
        val digits = if (value >= 1000) 32 else if (value >= 100) 42 else if (compact) 58 else 68
        Text("%02d".format(value), color = Color(0xFFFFF7E6), fontWeight = FontWeight.Bold,
            fontSize = (digits / scale).sp, lineHeight = (digits * 1.1f / scale).sp,
            letterSpacing = (-2).sp, maxLines = 1,
            modifier = Modifier.graphicsLayer { rotationX = turn.value; cameraDistance = 14 * density })
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.Black.copy(.72f)))
    }
}
