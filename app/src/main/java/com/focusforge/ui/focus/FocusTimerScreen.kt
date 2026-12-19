package com.focusforge.ui.focus

import android.content.Context
import android.os.BatteryManager
import com.focusforge.ui.components.tactile
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.data.prefs.FlipClockDisplayStyle
import com.focusforge.data.prefs.FlipClockTheme
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.domain.model.FocusPlan
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.service.FocusTimerService.TimerState
import com.focusforge.ui.components.ForgeCard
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
            delay(450L)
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

    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Clock preview
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                ) {
                    FlipClockBackdropCanvas(
                        theme = state.flipTheme,
                        palette = palette,
                        modifier = Modifier.matchParentSize()
                    )

                    if (state.flipTheme == FlipClockTheme.MIDNIGHT) {
                        Horizon(palette, nowZoned.second, false, Modifier.matchParentSize(), compact = true)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Minimal Top Bar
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
                                    text = if (state.timerState == TimerState.RUNNING) "Focus shield engaged"
                                    else "Tap for desk mode",
                                    color = palette.subtleText,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = { viewModel.openWorldClockModal() }) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = "World clock",
                                        tint = palette.subtleText
                                    )
                                }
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
                                        contentDescription = "Themes & display",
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

                        // Sleek Mode Selector Pill Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.chipContainer.copy(alpha = 0.85f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlipStageMode.entries.forEach { mode ->
                                val selected = state.stageMode == mode
                                val isTimerRunningElsewhere = state.timerState == TimerState.RUNNING &&
                                    mode != FlipStageMode.CLOCK
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) palette.cardTop else Color.Transparent)
                                        .clickable {
                                            val canSwitch = state.timerState == TimerState.IDLE ||
                                                state.timerState == TimerState.FINISHED ||
                                                mode == FlipStageMode.CLOCK ||
                                                isTimerRunningElsewhere
                                            if (canSwitch) viewModel.setStageMode(mode)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) palette.digitColor else palette.subtleText,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Theme shortcuts
                        val themeContext = LocalContext.current
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(availableThemes(themeContext)) { theme ->
                                val swatch = FlipClockPalette.from(theme)
                                val selected = state.flipTheme == theme
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) palette.cardTop else palette.chipContainer.copy(alpha = 0.6f)
                                        )
                                        .clickable { viewModel.setFlipTheme(theme) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(swatch.digitColor)
                                        )
                                        Text(
                                            text = theme.label,
                                            color = if (selected) palette.digitColor else palette.subtleText,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        // Tap to enter desk mode
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setFullscreenDesk(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            val dateStr = if (state.flipShowDate) nowZoned.format(DateTimeFormatter.ofPattern("yyyy/MM/dd")) else null
                            val weekdayStr = if (state.flipShowDate) nowZoned.format(DateTimeFormatter.ofPattern("EEEE")) else null

                            if (state.flipDisplayStyle == FlipClockDisplayStyle.ANALOG && state.stageMode == FlipStageMode.CLOCK) {
                                val dialSize = (maxWidth * 0.64f).coerceIn(190.dp, 250.dp)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    SimpleAnalogClockDial(
                                        now = nowZoned,
                                        palette = palette,
                                        showSeconds = state.flipShowSeconds,
                                        dialSize = dialSize
                                    )
                                    if (state.flipShowDate) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "$dateStr · $weekdayStr",
                                            color = palette.subtleText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            } else {
                                val firstText: String
                                val secondText: String
                                val thirdText: String?
                                val amPm: String?
                                val topHeader: String?
                                val bottomHeader: String?
                                val cornerSec: String?

                                if (state.stageMode == FlipStageMode.CLOCK) {
                                    val hr24 = nowZoned.hour
                                    val hr12 = if (hr24 % 12 == 0) 12 else hr24 % 12
                                    firstText = "%02d".format(if (state.flipUse24Hour) hr24 else hr12)
                                    secondText = "%02d".format(nowZoned.minute)
                                    thirdText = null
                                    amPm = if (state.flipUse24Hour) null else if (hr24 < 12) "AM" else "PM"
                                    topHeader = dateStr
                                    bottomHeader = weekdayStr
                                    cornerSec = if (state.flipShowSeconds) "%02d".format(nowZoned.second) else null
                                } else {
                                    firstText = timerFirst
                                    secondText = timerSecond
                                    thirdText = timerThird
                                    amPm = null
                                    topHeader = if (state.flipShowDate) state.stageMode.label else null
                                    bottomHeader = if (state.flipShowDate) weekdayStr else null
                                    cornerSec = null
                                }

                                if (thirdText != null) {
                                    val tileW = ((maxWidth - 20.dp) / 3f).coerceIn(82.dp, 114.dp)
                                    val tileH = tileW * 1.12f
                                    val digitSp = (tileW.value * 0.52f).sp
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SplitFlapTile(firstText, palette, fontFamily, tileW, tileH, digitSp, headerText = topHeader, onFlipTick = { viewModel.triggerFlipSoundIfEnabled() })
                                        SplitFlapTile(secondText, palette, fontFamily, tileW, tileH, digitSp, headerText = bottomHeader, onFlipTick = { viewModel.triggerFlipSoundIfEnabled() })
                                        SplitFlapTile(thirdText, palette, fontFamily, tileW, tileH, digitSp, onFlipTick = { viewModel.triggerFlipSoundIfEnabled() })
                                    }
                                } else {
                                    // Two large horizontal split-flap tiles cleanly sized inside the stage
                                    val tileW = ((maxWidth - 16.dp) / 2f).coerceIn(132.dp, 174.dp)
                                    val tileH = tileW * 1.06f
                                    val digitSp = (tileW.value * 0.54f).sp
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SplitFlapTile(
                                            valueText = firstText,
                                            palette = palette,
                                            fontFamily = fontFamily,
                                            tileWidth = tileW,
                                            tileHeight = tileH,
                                            fontSize = digitSp,
                                            headerText = topHeader,
                                            amPmBadge = amPm,
                                            onFlipTick = { viewModel.triggerFlipSoundIfEnabled() }
                                        )
                                        SplitFlapTile(
                                            valueText = secondText,
                                            palette = palette,
                                            fontFamily = fontFamily,
                                            tileWidth = tileW,
                                            tileHeight = tileH,
                                            fontSize = digitSp,
                                            headerText = bottomHeader,
                                            cornerSecondsText = cornerSec,
                                            onFlipTick = { viewModel.triggerFlipSoundIfEnabled() }
                                        )
                                    }
                                }
                            }
                        }

                        // Sleek Quick Action Strip inside Flip Clock Stage
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StageSmallTogglePill(
                                    label = if (state.flipDisplayStyle == FlipClockDisplayStyle.DIGITAL) "Flip" else "Analog",
                                    active = state.flipDisplayStyle == FlipClockDisplayStyle.ANALOG,
                                    palette = palette,
                                    onClick = {
                                        val next = if (state.flipDisplayStyle == FlipClockDisplayStyle.DIGITAL)
                                            FlipClockDisplayStyle.ANALOG else FlipClockDisplayStyle.DIGITAL
                                        viewModel.setFlipDisplayStyle(next)
                                    }
                                )
                                StageSmallTogglePill(
                                    label = if (state.flipTickSoundEnabled) "Tick On" else "Tick Off",
                                    active = state.flipTickSoundEnabled,
                                    palette = palette,
                                    onClick = { viewModel.setFlipTickSoundEnabled(!state.flipTickSoundEnabled) }
                                )
                            }

                            val rightMeta = buildString {
                                batteryPct?.let { append("$it%") }
                                if (state.todayResistedCount > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${state.todayResistedCount} resisted")
                                }
                            }.ifBlank { "Standby Ready" }

                            Text(
                                text = rightMeta,
                                color = palette.subtleText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 2A. Clock Mode: World Clocks Preview Strip -> Opens shot_5 Fullscreen World Clock
            if (state.stageMode == FlipStageMode.CLOCK) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("World Clock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { viewModel.openWorldClockModal() }) {
                            Text("Open All & Edit")
                        }
                    }
                }
                if (state.flipWorldZones.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.flipWorldZones) { zoneId ->
                                val info = WorldClockCatalog.formatCityRow(zoneId, nowZoned, state.flipUse24Hour)
                                Card(
                                    onClick = { viewModel.openWorldClockModal() },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column {
                                            Text(info.cityName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text(
                                                text = info.subtitleText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = info.timeText,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 20.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                imageVector = if (info.isNight) Icons.Default.Nightlight else Icons.Default.WbSunny,
                                                contentDescription = info.dayNightLabel,
                                                tint = if (info.isNight) Color(0xFFFACC15) else Color(0xFF60A5FA),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2B. Pomodoro / Timer / Stopwatch Controls & Block Shield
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
                            onFinishEarly = { viewModel.finishEarlyTimer() },
                            onStop = { viewModel.stopTimer() }
                        )
                    }
                }
            }

            // 3. Offline field recordings
            item {
                ForgeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Field recordings", fontWeight = FontWeight.Medium)
                            }
                            if (state.activeSound != AmbientSound.NONE) {
                                TextButton(onClick = { viewModel.selectAmbientSound(AmbientSound.NONE) }) {
                                    Text("Mute")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        AmbientSound.entries.drop(1).chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { sound ->
                                    val selected = state.activeSound == sound
                                    val icon = when (sound) {
                                        AmbientSound.RAIN -> Icons.Default.WaterDrop
                                        AmbientSound.BROWN_NOISE -> Icons.Default.Waves
                                        AmbientSound.FIREPLACE -> Icons.Default.LocalFireDepartment
                                        AmbientSound.FOREST_WIND -> Icons.Default.Park
                                        AmbientSound.FOCUS_DRONE -> Icons.Default.Nightlight
                                        else -> Icons.Default.Coffee
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.selectAmbientSound(if (selected) AmbientSound.NONE else sound) },
                                        modifier = Modifier.weight(1f).tactile(),
                                        shape = RoundedCornerShape(16.dp),
                                        leadingIcon = { Icon(if (selected) Icons.Default.GraphicEq else icon, null, Modifier.size(18.dp)) },
                                        label = { Text(sound.label, modifier = Modifier.padding(vertical = 8.dp)) }
                                    )
                                }
                            }
                        }
                        if (state.activeSound != AmbientSound.NONE) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Outlined.VolumeDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                Slider(
                                    value = state.soundVolume,
                                    onValueChange = { viewModel.setSoundVolume(it) },
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 4. Focus Blocking & Scheduled Routines
            item {
                ForgeCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Guard rules during focus", fontWeight = FontWeight.Medium)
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
                    Text("Focus routines", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    TextButton(onClick = { viewModel.openNewPlanDialog() }) { Text("New routine") }
                }
            }

            if (state.plans.isEmpty()) {
                item {
                    ForgeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Starter routines pair a duration, block mode, and offline soundscape.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Reading Hours", "", 30, FocusBlockMode.FOCUS, AmbientSound.FIREPLACE)
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Reading · 30m") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Deep Coding", "", 45, FocusBlockMode.STRICT, AmbientSound.RAIN)
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Deep work · 45m") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan("Meditation", "", 15, FocusBlockMode.NORMAL, AmbientSound.FOCUS_DRONE)
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.SelfImprovement, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Stillness · 15m") }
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
                timerState = state.timerState,
                palette = palette,
                theme = state.flipTheme,
                font = state.flipFont,
                displayStyle = state.flipDisplayStyle,
                use24h = state.flipUse24Hour,
                showSeconds = state.flipShowSeconds,
                showDate = state.flipShowDate,
                keepScreenOn = state.flipKeepScreenOn,
                flipTickSound = state.flipTickSoundEnabled,
                landscapeScale = state.flipLandscapeScale,
                brightness = state.flipBrightness,
                burnInProtection = state.flipBurnInProtection,
                activeSound = state.activeSound,
                now = nowZoned,
                timerFirst = timerFirst,
                timerSecond = timerSecond,
                timerThird = timerThird,
                onFlipTick = { viewModel.triggerFlipSoundIfEnabled() },
                onTogglePlayPause = {
                    when (state.timerState) {
                        TimerState.RUNNING -> viewModel.pauseTimer()
                        TimerState.PAUSED -> viewModel.resumeTimer()
                        else -> viewModel.startTimer()
                    }
                },
                onResetTimer = { viewModel.stopTimer() },
                onToggleDisplayStyle = {
                    val next = if (state.flipDisplayStyle == FlipClockDisplayStyle.DIGITAL)
                        FlipClockDisplayStyle.ANALOG else FlipClockDisplayStyle.DIGITAL
                    viewModel.setFlipDisplayStyle(next)
                },
                onToggleTickSound = { viewModel.setFlipTickSoundEnabled(!state.flipTickSoundEnabled) },
                onChangeLandscapeScale = { viewModel.setFlipLandscapeScale(it) },
                onChangeBrightness = { viewModel.setFlipBrightness(it) },
                onCycleTheme = { viewModel.cycleFlipTheme() },
                onOpenCustomizer = { viewModel.openFlipCustomizer() },
                onDismiss = { viewModel.setFullscreenDesk(false) }
            )
        }

        if (state.showFlipCustomizer) {
            FlipClockCustomizerDialog(
                currentTheme = state.flipTheme,
                currentFont = state.flipFont,
                currentDisplayStyle = state.flipDisplayStyle,
                use24h = state.flipUse24Hour,
                showSeconds = state.flipShowSeconds,
                showDate = state.flipShowDate,
                keepScreenOn = state.flipKeepScreenOn,
                flipTickSound = state.flipTickSoundEnabled,
                landscapeScale = state.flipLandscapeScale,
                brightness = state.flipBrightness,
                burnInProtection = state.flipBurnInProtection,
                onSelectTheme = { viewModel.setFlipTheme(it) },
                onSelectFont = { viewModel.setFlipFont(it) },
                onSelectDisplayStyle = { viewModel.setFlipDisplayStyle(it) },
                onToggle24h = { viewModel.setFlipUse24Hour(it) },
                onToggleSeconds = { viewModel.setFlipShowSeconds(it) },
                onToggleDate = { viewModel.setFlipShowDate(it) },
                onToggleKeepScreenOn = { viewModel.setFlipKeepScreenOn(it) },
                onToggleFlipTickSound = { viewModel.setFlipTickSoundEnabled(it) },
                onChangeLandscapeScale = { viewModel.setFlipLandscapeScale(it) },
                onChangeBrightness = { viewModel.setFlipBrightness(it) },
                onToggleBurnInProtection = { viewModel.setFlipBurnInProtection(it) },
                onDismiss = { viewModel.closeFlipCustomizer() }
            )
        }

        if (state.showWorldClockModal) {
            WorldClockFullModal(
                selectedZones = state.flipWorldZones,
                now = nowZoned,
                use24h = state.flipUse24Hour,
                palette = palette,
                onToggleZone = { viewModel.toggleWorldZone(it) },
                onDismiss = { viewModel.closeWorldClockModal() }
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
private fun StageSmallTogglePill(
    label: String,
    active: Boolean,
    palette: FlipClockPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) palette.cardTop else palette.chipContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(
            text = label,
            color = if (active) palette.accent else palette.subtleText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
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

    ForgeCard(cornerRadius = 12.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plan.title, fontWeight = FontWeight.Medium)
                    Text(
                        text = plan.blockMode.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "$scheduleText · ${plan.blockedPackages.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onStart) {
                Icon(Icons.Outlined.PlayCircle, contentDescription = "Start session", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit session", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            if (plan.startTime != null) {
                Switch(checked = plan.isEnabled, onCheckedChange = { onToggle() })
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete session", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}
