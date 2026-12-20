package com.focusforge.ui.home

import com.focusforge.ui.components.tactile
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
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
internal fun Horizon(modifier: Modifier, progress: Float = 0f, days: Int = 0) {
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
        // Each qualifying day grows a new pine along the ridge.
        repeat(days.coerceIn(0, 30)) { i ->
            val x = w * (.985f - ((i * 11) % 30) * .017f)
            val base = h * (.85f + .065f * sin(x / w * 9f))
            val height = h * (.11f + .022f * (i % 5))
            val pine = Path().apply {
                moveTo(x, base - height)
                lineTo(x + height * .21f, base)
                lineTo(x - height * .21f, base)
                close()
            }
            drawPath(pine, Color(0xFF0B3433))
        }
        drawRect(Brush.horizontalGradient(listOf(Color(0xEF0A2529), Color(0xB40A2529), Color.Transparent), endX = w * .77f))
    }
}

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
    Column(Modifier.fillMaxWidth().animateContentSize().clip(RoundedCornerShape(26.dp)).background(Night)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 164.dp)) {
            val world = com.focusforge.ui.stats.Habitat.entries.firstOrNull {
                it.name == prefs.getString("habitat", null)
            } ?: when (java.time.LocalTime.now().hour) {
                in 6..15 -> com.focusforge.ui.stats.Habitat.RIDGE
                in 16..18 -> com.focusforge.ui.stats.Habitat.COAST
                else -> com.focusforge.ui.stats.Habitat.MOON
            }
            com.focusforge.ui.stats.Landscape(world, state.medalDays, Modifier.matchParentSize(), progress)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                listOf(Color(0xE6081B21),Color(0x99061B1D),Color.Transparent), endX = with(androidx.compose.ui.platform.LocalDensity.current) { 265.dp.toPx() })))

            Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp)) {
                Text(when {
                    running -> "IN SESSION"
                    active -> "PAUSED"
                    state.activeTimerState == TimerState.FINISHED -> "SESSION COMPLETE"
                    state.todayFocusMinutes >= plan.goal -> "DAILY GOAL MET"
                    state.todayFocusMinutes > 0 -> "WELCOME BACK"
                    else -> "FOCUS TIMER"
                }, color = Mint, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                AnimatedContent(
                    targetState = seconds,
                    transitionSpec = {
                        (slideInVertically { it / 3 } + fadeIn(tween(165))) togetherWith
                            (slideOutVertically { -it / 3 } + fadeOut(tween(115)))
                    }, label = "Clock roll"
                ) { time ->
                    Text("%02d:%02d".format(time / 60, time % 60), color = Color.White,
                        fontWeight = FontWeight.Medium, fontSize = if (time >= 6000) 43.sp else 54.sp,
                        letterSpacing = (-2).sp, lineHeight = 65.sp, maxLines = 1)
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = edit)
                    .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Edit, null, tint = Mint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(state.todayIntention.ifBlank { "What will you work on?" }, color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active) {
                val choices = listOf(10, 15, 25, 50)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(Color(0x66071519)).padding(3.dp)) {
                        val cell = maxWidth / choices.size
                        val x by animateDpAsState(cell * choices.indexOf(minutes).coerceAtLeast(0),
                            spring(.83f, 425f), label = "Duration slider")
                        Box(Modifier.offset(x=x).width(cell).height(48.dp)
                            .background(Color(0xFF284E49), RoundedCornerShape(16.dp))
                            .border(1.dp,Mint.copy(.24f),RoundedCornerShape(16.dp)))
                        Row(Modifier.fillMaxWidth()) {
                            choices.forEach { choice ->
                                val selected = choice == minutes
                                Box(Modifier.weight(1f).height(48.dp).tactile(.92f)
                                    .semantics { this.selected = selected }
                                    .clickable(role=Role.Button, onClickLabel="Set $choice minutes") {
                                        minutes = choice
                                        prefs.edit().putInt("duration",choice).apply()
                                    }, contentAlignment=Alignment.Center) {
                                    Text("${choice}m", color=if(selected) Mint else Color(0xFFBED5D1),
                                        fontSize=14.sp, fontWeight=if(selected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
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
                }, modifier = Modifier.weight(1f).tactile(.95f).heightIn(min = 56.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFC0F9E7),Mint,Color(0xFF73D8B9))),RoundedCornerShape(28.dp))
                    .border(1.dp,Color.White.copy(.5f),RoundedCornerShape(28.dp)),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Night),
                    contentPadding = PaddingValues(10.dp), shape = RoundedCornerShape(28.dp)) {
                    Icon(if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(5.dp))
                    androidx.compose.animation.AnimatedContent(
                        targetState = if (running) "Pause" else if (active) "Resume" else "Start focus",
                        label = "Timer action"
                    ) { Text(it, fontWeight = FontWeight.Bold) }
                }
                if (active) {
                    TextButton(onClick = viewModel::finishEarlyActiveFocus) { Text("Done", color = Mint) }
                    IconButton(onClick = viewModel::stopActiveFocus) { Icon(Icons.Outlined.Stop, "Stop without saving", tint = Color.White) }
                }
            }
            if (!active) {
                val left = plan.goal - state.todayFocusMinutes
                val hint = if (left <= 0) "Daily goal reached · ${plan.goal} min" else
                    "${plan.cue} · $left min left of ${plan.goal} today"
                Text(hint, color = Mint, modifier = Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.labelMedium)
            }
            if (failed && !active) Text("Timer couldn’t start. Open timer settings and retry.", color = Color.White)
        }
    }
}
