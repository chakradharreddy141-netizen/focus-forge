package com.focusforge.ui.streaks

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.data.prefs.WallpaperTemplate
import com.focusforge.domain.model.Streak
import com.focusforge.domain.streak.StreakManager
import com.focusforge.ui.components.ForgeCard
import com.focusforge.ui.components.ForgeSectionHeader
import com.focusforge.wallpaper.WallpaperTarget
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun StreaksScreen(viewModel: StreaksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.showAddDialog() }) {
                Icon(Icons.Outlined.Add, contentDescription = "Add intention", modifier = Modifier.size(20.dp))
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Rhythm",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Optional check-ins; rest days never erase completed progress",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.openWallpaperStudio() },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wallpaper")
                    }
                }
            }

            if (state.streaks.isEmpty()) {
                item {
                    ForgeCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Choose a quiet rhythm to follow",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Pick a template below or tap the add button for a custom intention.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val presets = listOf(
                                    Icons.Outlined.Block to "Short-form pause",
                                    Icons.Outlined.Timer to "Daily focus block",
                                    Icons.Outlined.MenuBook to "Evening reading",
                                    Icons.Outlined.DirectionsWalk to "Outdoor walk"
                                )
                                items(presets) { (icon, label) ->
                                    AssistChip(
                                        onClick = { viewModel.createStreak(label, "", true) },
                                        leadingIcon = {
                                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(state.streaks, key = { it.id }) { streak ->
                    RhythmCard(
                        streak = streak,
                        consistency = state.consistencyByStreak[streak.id],
                        isSelected = state.selectedStreak?.id == streak.id,
                        onSelect = { viewModel.selectStreak(streak) },
                        onCheckIn = { viewModel.checkIn(streak.id) },
                        onReset = { viewModel.resetStreak(streak.id) },
                        onDelete = { viewModel.deleteStreak(streak) },
                        onToggleWallpaper = { viewModel.toggleWallpaper(streak) }
                    )
                }

                if (state.selectedStreak != null && state.heatmapData.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForgeSectionHeader(title = "Monthly view (${state.selectedStreak?.name})")
                            HeatmapCalendar(data = state.heatmapData)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                PauseAndBreatheCard()
            }

            item { Spacer(modifier = Modifier.height(64.dp)) }
        }

        if (state.showAddDialog) {
            AddRhythmDialog(
                onDismiss = { viewModel.hideAddDialog() },
                onCreate = { name, wallpaper ->
                    viewModel.createStreak(name, "", wallpaper)
                }
            )
        }

        if (state.showWallpaperStudio) {
            WallpaperStudioDialog(
                state = state,
                onDismiss = { viewModel.closeWallpaperStudio() },
                onSelectTemplate = { viewModel.selectWallpaperTemplate(it) },
                onApply = { viewModel.applyWallpaper(it) }
            )
        }
    }
}

@Composable
fun RhythmCard(
    streak: Streak,
    consistency: StreakManager.ConsistencySummary?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onCheckIn: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onToggleWallpaper: () -> Unit
) {
    val today = LocalDate.now()
    val checkedInToday = streak.lastCheckIn == today
    var confirmReset by remember { mutableStateOf(false) }

    ForgeCard(
        onClick = onSelect,
        containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (checkedInToday) Icons.Outlined.CheckCircle else Icons.Outlined.EventAvailable,
                    contentDescription = null,
                    tint = if (checkedInToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = streak.name, fontWeight = FontWeight.Medium)
                    val consistencyText = consistency?.let {
                        "30d: ${it.rolling30DayCount}/30 · Total: ${it.totalCheckInDays}d"
                    } ?: "Best run: ${streak.bestCount}d"
                    Text(
                        text = consistencyText + if (streak.showOnWallpaper) " · Lock wallpaper" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${streak.currentCount}",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "current",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onCheckIn,
                        enabled = !checkedInToday,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (checkedInToday) "Logged today" else "Mark today")
                    }
                    IconButton(onClick = onToggleWallpaper) {
                        Icon(
                            if (streak.showOnWallpaper) Icons.Outlined.Wallpaper else Icons.Outlined.Image,
                            contentDescription = "Toggle lock screen display",
                            tint = if (streak.showOnWallpaper) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { confirmReset = true }) {
                        Icon(
                            Icons.Outlined.RestartAlt,
                            contentDescription = "Reset counter",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset current counter") },
            text = { Text("This sets the consecutive counter to 0 while keeping your completed days intact.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    onReset()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun HeatmapCalendar(data: Map<LocalDate, Boolean>) {
    val today = LocalDate.now()
    val monthStart = today.withDayOfMonth(1)
    val daysInMonth = today.month.length(today.isLeapYear)
    val firstDayOfWeek = monthStart.dayOfWeek.value % 7

    ForgeCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(36.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val cells = mutableListOf<LocalDate?>()
            repeat(firstDayOfWeek) { cells.add(null) }
            for (day in 1..daysInMonth) {
                cells.add(monthStart.withDayOfMonth(day))
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(7),
                modifier = Modifier.height(((cells.size / 7 + 1) * 40).dp),
                userScrollEnabled = false
            ) {
                items(cells) { date ->
                    if (date == null) {
                        Box(modifier = Modifier.size(36.dp))
                    } else {
                        val isChecked = data[date] == true
                        val isToday = date == today
                        val isFuture = date.isAfter(today)

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        isChecked -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.surfaceVariant
                                        isFuture -> Color.Transparent
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${date.dayOfMonth}",
                                style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                                color = when {
                                    isChecked -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.primary
                                    isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PauseAndBreatheCard() {
    var activeRescue by remember { mutableStateOf(false) }

    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!activeRescue) {
                Text(
                    text = "Pause before opening a distraction",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "A short breathing cadence helps impulse waves pass without pressure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { activeRescue = true },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Outlined.Air, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pause and breathe")
                }
            } else {
                BreathingExercise(onDone = { activeRescue = false })
            }
        }
    }
}

@Composable
fun BreathingExercise(onDone: () -> Unit) {
    val context = LocalContext.current
    val reducedMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    var secondsElapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            secondsElapsed++
        }
    }

    val cycleSec = secondsElapsed % 12
    val phaseText = when {
        cycleSec < 4 -> "Inhale (${4 - cycleSec}s)"
        cycleSec < 8 -> "Hold (${8 - cycleSec}s)"
        else -> "Exhale (${12 - cycleSec}s)"
    }
    val targetScale = when {
        reducedMotion -> 1f
        cycleSec < 4 -> 1.12f
        cycleSec < 8 -> 1.12f
        else -> 0.92f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 800, easing = FastOutSlowInEasing),
        label = "breathScale"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Elapsed ${secondsElapsed / 60}:${"%02d".format(secondsElapsed % 60)}",
            style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Surface(
            modifier = Modifier
                .size(104.dp)
                .scale(animatedScale),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = phaseText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
            onClick = onDone,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Close exercise")
        }
    }
}

@Composable
fun WallpaperStudioDialog(
    state: StreaksUiState,
    onDismiss: () -> Unit,
    onSelectTemplate: (WallpaperTemplate) -> Unit,
    onApply: (WallpaperTarget) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lock screen wallpaper") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                state.previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Wallpaper preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WallpaperTemplate.entries) { tmpl ->
                        FilterChip(
                            selected = state.selectedTemplate == tmpl,
                            onClick = { onSelectTemplate(tmpl) },
                            label = {
                                Text(
                                    tmpl.name.lowercase()
                                        .replace('_', ' ')
                                        .replaceFirstChar { it.uppercase() }
                                )
                            }
                        )
                    }
                }

                state.wallpaperMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onApply(WallpaperTarget.LOCK_SCREEN) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Lock screen")
                    }
                    OutlinedButton(
                        onClick = { onApply(WallpaperTarget.BOTH) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Both")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun AddRhythmDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var showOnWallpaper by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New intention") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Intention") },
                    placeholder = { Text("Evening reading") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = showOnWallpaper,
                        onCheckedChange = { showOnWallpaper = it }
                    )
                    Text("Include on lock screen wallpaper")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), showOnWallpaper) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
