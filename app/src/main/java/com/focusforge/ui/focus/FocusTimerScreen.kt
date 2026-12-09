package com.focusforge.ui.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.model.*
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.service.FocusTimerService.TimerState
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FocusTimerScreen(viewModel: FocusTimerViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openNewPlanDialog() },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add New Session") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = state.activePlanTitle ?: "Focus",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Digital Silence · Calm, intentional sessions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.activeSound != AmbientSound.NONE) {
                        AssistChip(
                            onClick = { viewModel.selectAmbientSound(AmbientSound.NONE) },
                            leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(state.activeSound.label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            // Mode selector (Pomodoro / Timer / Stopwatch)
            item {
                FocusTypeSelector(
                    selected = state.focusType,
                    onSelect = { viewModel.setFocusType(it) },
                    enabled = state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED
                )
            }

            // Calm Focus Intensity Mode (Normal / Focus / Strict) inspired by Digital Silence
            if (state.timerState == TimerState.IDLE || state.timerState == TimerState.FINISHED) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Session Block Intensity", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FocusBlockMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = state.quickBlockMode == mode,
                                        onClick = { viewModel.setQuickBlockMode(mode) },
                                        label = {
                                            Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                                        },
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
            }

            // Circular timer dial + calm feedback loop pill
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

            // Positive Calm Feedback Banner
            if (state.timerState == TimerState.RUNNING || state.todayResistedCount > 0) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Spa,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    state.todayResistedCount > 0 -> "You're doing great · ${state.todayResistedCount} urges resisted today"
                                    state.activeShieldedPackagesCount > 0 -> "${state.activeShieldedPackagesCount} apps quietly shielded"
                                    else -> "Calm focus mode active"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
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

            // Data Stream Today (Calm Progress Curve inspired by Digital Silence Screen 4)
            item {
                FocusDataStreamCard(
                    points = state.dataStreamPoints,
                    blockedCount = state.todayBlockedAttempts,
                    resistedCount = state.todayResistedCount
                )
            }

            // Next Sessions / Scheduled Digital Silence Routines
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Next Sessions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { viewModel.openNewPlanDialog() }) {
                        Text("+ New Routine")
                    }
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
                                text = "Create calm distraction-free sessions for Study, Reading, or Sleep.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan(
                                                "Reading Hours", "📖", 30, FocusBlockMode.FOCUS, AmbientSound.RAIN
                                            )
                                        },
                                        label = { Text("📖 Reading (30m)") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan(
                                                "Project Work", "💻", 45, FocusBlockMode.STRICT, AmbientSound.BROWN_NOISE
                                            )
                                        },
                                        label = { Text("💻 Deep Work (45m)") }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = {
                                            viewModel.createStarterPlan(
                                                "Meditation", "🧘", 15, FocusBlockMode.NORMAL, AmbientSound.FOCUS_DRONE
                                            )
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

            // Quick App Blocking During Unplanned Sessions
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Guard All Configured Rules While Active", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Applies chosen block intensity to all configured apps during quick timers",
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
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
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
                items(state.sessionHistory.take(8), key = { it.id }) { session ->
                    SessionHistoryItem(session)
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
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

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(fillTop, fillBottom))
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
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

@Composable
fun FocusPlanEditorDialog(
    existing: FocusPlan?,
    installedApps: List<FocusSelectableApp>,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean, Int, LocalTime?, LocalTime?, Set<DayOfWeek>, FocusBlockMode, List<String>, AmbientSound) -> Unit
) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "Reading Hours") }
    var emoji by remember(existing?.id) { mutableStateOf(existing?.emoji ?: "📖") }
    var isPomodoro by remember(existing?.id) { mutableStateOf(existing?.isPomodoro ?: false) }
    var durationMinutes by remember(existing?.id) { mutableIntStateOf(existing?.durationMinutes ?: 30) }
    var useSchedule by remember(existing?.id) { mutableStateOf(existing?.startTime != null && existing.endTime != null) }
    var startHour by remember(existing?.id) { mutableIntStateOf(existing?.startTime?.hour ?: 21) }
    var startMinute by remember(existing?.id) { mutableIntStateOf(existing?.startTime?.minute ?: 30) }
    var endHour by remember(existing?.id) { mutableIntStateOf(existing?.endTime?.hour ?: 22) }
    var endMinute by remember(existing?.id) { mutableIntStateOf(existing?.endTime?.minute ?: 0) }
    var days by remember(existing?.id) {
        mutableStateOf(existing?.daysOfWeek?.takeIf { it.isNotEmpty() } ?: DayOfWeek.entries.toSet())
    }
    var blockMode by remember(existing?.id) { mutableStateOf(existing?.blockMode ?: FocusBlockMode.FOCUS) }
    var selectedPkgs by remember(existing?.id) {
        mutableStateOf(
            existing?.blockedPackages?.toSet()
                ?: installedApps.filter { it.category == AppIntentCategory.DISTRACTING }.map { it.packageName }.toSet()
        )
    }
    var ambientSound by remember(existing?.id) {
        mutableStateOf(
            existing?.ambientSound?.let { s -> runCatching { AmbientSound.valueOf(s) }.getOrNull() }
                ?: AmbientSound.NONE
        )
    }
    var appFilter by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Focus Session" else "Edit ${existing.title}") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Session intention") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("📖" to "Reading", "💻" to "Project", "🧘" to "Meditation", "🏋️" to "Workout")) { (ic, name) ->
                            FilterChip(
                                selected = emoji == ic,
                                onClick = {
                                    emoji = ic
                                    if (existing == null) title = name
                                },
                                label = { Text("$ic $name") }
                            )
                        }
                    }
                }

                item {
                    Text("Timing", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isPomodoro && !useSchedule,
                            onClick = { isPomodoro = false; useSchedule = false },
                            label = { Text("Timer") }
                        )
                        FilterChip(
                            selected = isPomodoro,
                            onClick = { isPomodoro = true; useSchedule = false; durationMinutes = 25 },
                            label = { Text("Pomodoro") }
                        )
                        FilterChip(
                            selected = useSchedule,
                            onClick = { useSchedule = true; isPomodoro = false },
                            label = { Text("Schedule Window") }
                        )
                    }
                }

                if (!useSchedule) {
                    item {
                        Text("Duration: ${durationMinutes}m")
                        Slider(
                            value = durationMinutes.toFloat(),
                            onValueChange = { durationMinutes = (it / 5f).roundToInt() * 5 },
                            valueRange = 5f..120f
                        )
                    }
                } else {
                    item {
                        Text("Window: ${"%02d:%02d".format(startHour, startMinute)} to ${"%02d:%02d".format(endHour, endMinute)}")
                        Slider(
                            value = (startHour * 2 + if (startMinute >= 30) 1 else 0).toFloat(),
                            onValueChange = {
                                val slot = it.roundToInt().coerceIn(0, 47)
                                startHour = slot / 2
                                startMinute = if (slot % 2 == 1) 30 else 0
                            },
                            valueRange = 0f..47f
                        )
                        Slider(
                            value = (endHour * 2 + if (endMinute >= 30) 1 else 0).toFloat(),
                            onValueChange = {
                                val slot = it.roundToInt().coerceIn(0, 47)
                                endHour = slot / 2
                                endMinute = if (slot % 2 == 1) 30 else 0
                            },
                            valueRange = 0f..47f
                        )
                        Text("Repeat on", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DayOfWeek.entries) { d ->
                                val selected = d in days
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            days = if (selected) days - d else days + d
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = d.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Select Block Mode", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusBlockMode.entries.forEach { m ->
                            FilterChip(
                                selected = blockMode == m,
                                onClick = { blockMode = m },
                                label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = when (blockMode) {
                            FocusBlockMode.NORMAL -> "Normal: short 5s reminder pause without locking you out"
                            FocusBlockMode.FOCUS -> "Focus: balanced 15s intentional pause"
                            FocusBlockMode.STRICT -> "Strict: blocks interruptions completely until session completes"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Text("Ambient Music (Optional)", fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AmbientSound.entries) { sound ->
                            FilterChip(
                                selected = ambientSound == sound,
                                onClick = { ambientSound = sound },
                                label = { Text(sound.label) }
                            )
                        }
                    }
                }

                item {
                    Text("Apps to Guard (${selectedPkgs.size})", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = appFilter,
                        onValueChange = { appFilter = it },
                        label = { Text("Search apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val filteredApps = installedApps.filter {
                    appFilter.isBlank() || it.appName.contains(appFilter, ignoreCase = true)
                }
                items(filteredApps, key = { it.packageName }) { app ->
                    val checked = app.packageName in selectedPkgs
                    val (tagText, tagColor) = when (app.category) {
                        AppIntentCategory.DISTRACTING -> "Distracting" to Color(0xFFFF6B6B)
                        AppIntentCategory.NEUTRAL -> "Neutral" to Color(0xFF60A5FA)
                        AppIntentCategory.ESSENTIAL -> "Essential" to Color(0xFF4ADE80)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPkgs = if (checked) selectedPkgs - app.packageName else selectedPkgs + app.packageName
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selectedPkgs = if (it) selectedPkgs + app.packageName else selectedPkgs - app.packageName
                            }
                        )
                        Text(app.appName, modifier = Modifier.weight(1f))
                        Surface(
                            color = tagColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = tagText,
                                color = tagColor,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title,
                        emoji,
                        isPomodoro,
                        durationMinutes,
                        if (useSchedule) LocalTime.of(startHour, startMinute) else null,
                        if (useSchedule) LocalTime.of(endHour, endMinute) else null,
                        days.ifEmpty { DayOfWeek.entries.toSet() },
                        blockMode,
                        selectedPkgs.toList(),
                        ambientSound
                    )
                }
            ) {
                Text("Save Session")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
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
                Text(
                    text = "PAUSED",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (timerState == TimerState.FINISHED) {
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
