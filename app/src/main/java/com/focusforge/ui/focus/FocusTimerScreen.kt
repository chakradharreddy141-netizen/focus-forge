package com.focusforge.ui.focus

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun FocusTimerScreen(viewModel: FocusTimerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    var nowZoned by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowZoned = ZonedDateTime.now()
            delay(500L)
        }
    }

    DisposableEffect(view, state.flipKeepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = state.flipKeepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    val palette = remember(state.flipTheme) { FlipClockPalette.from(state.flipTheme) }
    val fontFamily = remember(state.flipFont) { state.flipFont.toFontFamily() }

    val displayMs = when {
        state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED ->
            if (state.focusType == FocusType.STOPWATCH) 0L else state.selectedMinutes * 60_000L
        state.focusType == FocusType.STOPWATCH -> state.elapsedMs
        else -> state.remainingMs
    }
    val totalSec = (displayMs / 1000L).coerceAtLeast(0L)
    val tHrs = totalSec / 3600L
    val tMin = (totalSec % 3600L) / 60L
    val tSec = totalSec % 60L
    val timerFirst = if (tHrs > 0L) "%02d".format(tHrs) else "%02d".format(tMin)
    val timerSecond = if (tHrs > 0L) "%02d".format(tMin) else "%02d".format(tSec)
    val timerThird = if (tHrs > 0L) "%02d".format(tSec) else null

    val batteryPct = remember(nowZoned.minute) {
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }.getOrNull()
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openNewPlanDialog() },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Routine") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Minimalist Flip Clock Desk Stage Card (inspired by com.wssc.simpleclock)
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.background)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top bar inside Flip Clock desk card
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.activePlanTitle ?: "Flip Clock",
                                    color = palette.digitColor,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (state.timerState == TimerState.RUNNING) "Focus guard active"
                                    else "Desk Clock · World Time · Pomodoro",
                                    color = palette.subtleText,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = { viewModel.toggleFloatingClock() }) {
                                    Icon(
                                        imageVector = Icons.Default.PictureInPictureAlt,
                                        contentDescription = "Floating clock",
                                        tint = if (state.isFloatingClockActive) palette.accent else palette.subtleText
                                    )
                                }
                                IconButton(onClick = { viewModel.openFlipCustomizer() }) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = "Customize flip clock",
                                        tint = palette.subtleText
                                    )
                                }
                                IconButton(onClick = { viewModel.setFullscreenDesk(true) }) {
                                    Icon(
                                        imageVector = Icons.Default.Fullscreen,
                                        contentDescription = "Fullscreen desk clock",
                                        tint = palette.digitColor
                                    )
                                }
                            }
                        }

                        // Mode tabs (Clock / Pomodoro / Timer / Stopwatch)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FlipStageMode.entries.forEach { mode ->
                                val selected = state.stageMode == mode
                                val isTimerRunningElsewhere = state.timerState == TimerState.RUNNING &&
                                    mode != FlipStageMode.CLOCK
                                Surface(
                                    color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.chipContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            val canSwitch = state.timerState == TimerState.IDLE ||
                                                state.timerState == TimerState.FINISHED ||
                                                mode == FlipStageMode.CLOCK ||
                                                isTimerRunningElsewhere
                                            if (canSwitch) viewModel.setStageMode(mode)
                                        }
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) palette.accent else palette.subtleText,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Split-Flap 3D Clock Tiles (tap to enter full-screen desk clock)
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setFullscreenDesk(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            val firstText: String
                            val secondText: String
                            val thirdText: String?
                            val amPm: String?
                            val cap1: String
                            val cap2: String
                            val cap3: String?

                            if (state.stageMode == FlipStageMode.CLOCK) {
                                val hr24 = nowZoned.hour
                                val hr12 = if (hr24 % 12 == 0) 12 else hr24 % 12
                                firstText = "%02d".format(if (state.flipUse24Hour) hr24 else hr12)
                                secondText = "%02d".format(nowZoned.minute)
                                thirdText = if (state.flipShowSeconds) "%02d".format(nowZoned.second) else null
                                amPm = if (state.flipUse24Hour) null else if (hr24 < 12) "AM" else "PM"
                                cap1 = "HR"
                                cap2 = "MIN"
                                cap3 = "SEC"
                            } else {
                                firstText = timerFirst
                                secondText = timerSecond
                                thirdText = timerThird
                                amPm = null
                                cap1 = if (tHrs > 0L) "HR" else "MIN"
                                cap2 = if (tHrs > 0L) "MIN" else "SEC"
                                cap3 = if (tHrs > 0L) "SEC" else null
                            }

                            val tileCount = if (thirdText != null) 3 else 2
                            val tileW = ((maxWidth - 28.dp) / tileCount).coerceIn(82.dp, 140.dp)
                            val tileH = tileW * 1.15f
                            val digitSp = (tileW.value * 0.5f).sp

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SplitFlapTile(
                                    valueText = firstText,
                                    palette = palette,
                                    fontFamily = fontFamily,
                                    tileWidth = tileW,
                                    tileHeight = tileH,
                                    fontSize = digitSp,
                                    amPmBadge = amPm,
                                    bottomCaption = cap1
                                )
                                SplitFlapTile(
                                    valueText = secondText,
                                    palette = palette,
                                    fontFamily = fontFamily,
                                    tileWidth = tileW,
                                    tileHeight = tileH,
                                    fontSize = digitSp,
                                    bottomCaption = cap2
                                )
                                if (thirdText != null) {
                                    SplitFlapTile(
                                        valueText = thirdText,
                                        palette = palette,
                                        fontFamily = fontFamily,
                                        tileWidth = tileW,
                                        tileHeight = tileH,
                                        fontSize = digitSp,
                                        bottomCaption = cap3
                                    )
                                }
                            }
                        }

                        // Date + Battery + Offline Urge Counter Footer
                        if (state.flipShowDate || batteryPct != null || state.todayResistedCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.flipShowDate) {
                                    val dateLabel = remember(nowZoned.toLocalDate()) {
                                        nowZoned.format(DateTimeFormatter.ofPattern("EEE · MMM d")).uppercase()
                                    }
                                    Text(
                                        text = dateLabel,
                                        color = palette.subtleText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.sp
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }

                                val rightMeta = buildString {
                                    batteryPct?.let { append("BAT $it%") }
                                    if (state.todayResistedCount > 0) {
                                        if (isNotEmpty()) append(" · ")
                                        append("${state.todayResistedCount} resisted")
                                    }
                                }.ifBlank { "Tap clock for fullscreen" }

                                Text(
                                    text = rightMeta,
                                    color = palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 2A. Clock Mode: World Clocks Strip (100% offline ZoneId lookup)
            if (state.stageMode == FlipStageMode.CLOCK) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("World Clocks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { viewModel.openWorldClockPicker() }) {
                            Text("+ Edit Cities")
                        }
                    }
                }
                if (state.flipWorldZones.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.flipWorldZones) { zoneId ->
                                val (city, timeStr, offsetStr) = WorldClockCatalog.formatCitySnapshot(
                                    zoneId, nowZoned, state.flipUse24Hour
                                )
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(city, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(timeStr, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                                        Text(offsetStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2B. Pomodoro / Timer / Stopwatch Controls & Intensity Strip
            if (state.stageMode != FlipStageMode.CLOCK) {
                if (state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Focus Block Intensity", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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

                    if (state.focusType != FocusType.STOPWATCH) {
                        item {
                            DurationPicker(selectedMinutes = state.selectedMinutes, onSelect = { viewModel.setMinutes(it) })
                        }
                    }
                }

                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TimerControls(
                            timerState = state.timerState,
                            onStart = { viewModel.startTimer() },
                            onPause = { viewModel.pauseTimer() },
                            onResume = { viewModel.resumeTimer() },
                            onStop = { viewModel.stopTimer() }
                        )
                    }
                }
            }

            // 3. Ambient Sound Synthesizer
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

            // 4. Focus Blocking & Scheduled Routines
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
                            Text("Guard Configured Rules During Timers", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Applies selected block intensity during Pomodoro or countdown sessions",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Focus Routines", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                                text = "One-tap routines for Reading, Coding, or Deep Study paired with the Flip Clock.",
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
                FocusDataStreamCard(
                    points = state.dataStreamPoints,
                    blockedCount = state.todayBlockedAttempts,
                    resistedCount = state.todayResistedCount
                )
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
                items(state.sessionHistory.take(6), key = { it.id }) { session ->
                    SessionHistoryItem(session)
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }

        if (state.isFullscreenDesk) {
            FullscreenFlipClockOverlay(
                mode = state.stageMode,
                palette = palette,
                font = state.flipFont,
                use24h = state.flipUse24Hour,
                showSeconds = state.flipShowSeconds,
                showDate = state.flipShowDate,
                keepScreenOn = state.flipKeepScreenOn,
                now = nowZoned,
                timerFirst = timerFirst,
                timerSecond = timerSecond,
                timerThird = timerThird,
                statusLabel = state.activePlanTitle ?: state.stageMode.label,
                onDismiss = { viewModel.setFullscreenDesk(false) }
            )
        }

        if (state.showFlipCustomizer) {
            FlipClockCustomizerDialog(
                currentTheme = state.flipTheme,
                currentFont = state.flipFont,
                use24h = state.flipUse24Hour,
                showSeconds = state.flipShowSeconds,
                showDate = state.flipShowDate,
                keepScreenOn = state.flipKeepScreenOn,
                onSelectTheme = { viewModel.setFlipTheme(it) },
                onSelectFont = { viewModel.setFlipFont(it) },
                onToggle24h = { viewModel.setFlipUse24Hour(it) },
                onToggleSeconds = { viewModel.setFlipShowSeconds(it) },
                onToggleDate = { viewModel.setFlipShowDate(it) },
                onToggleKeepScreenOn = { viewModel.setFlipKeepScreenOn(it) },
                onDismiss = { viewModel.closeFlipCustomizer() }
            )
        }

        if (state.showWorldClockPicker) {
            WorldClockPickerDialog(
                selectedZones = state.flipWorldZones,
                onToggleZone = { viewModel.toggleWorldZone(it) },
                onDismiss = { viewModel.closeWorldClockPicker() }
            )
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
