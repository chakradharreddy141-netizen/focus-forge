package com.focusforge.ui.streaks

import androidx.compose.animation.core.*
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.data.prefs.WallpaperTemplate
import com.focusforge.domain.model.Streak
import com.focusforge.wallpaper.WallpaperTarget
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun StreaksScreen(viewModel: StreaksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.showAddDialog() }) {
                Icon(Icons.Default.Add, contentDescription = "Add streak")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Streaks",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalButton(onClick = { viewModel.openWallpaperStudio() }) {
                        Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wallpaper")
                    }
                }
            }

            if (state.streaks.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🔥", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Start your first streak", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Quick templates (tap to create):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val presets = listOf(
                                    "🚫" to "No Reels/Shorts",
                                    "🔥" to "Clean Streak",
                                    "📚" to "Deep Study",
                                    "💪" to "Daily Workout"
                                )
                                items(presets) { (emoji, label) ->
                                    AssistChip(
                                        onClick = { viewModel.createStreak(label, emoji, true) },
                                        label = { Text("$emoji $label") }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(state.streaks, key = { it.id }) { streak ->
                    StreakCard(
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
                        Text(
                            text = "This Month (${state.selectedStreak?.name})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HeatmapCalendar(data = state.heatmapData)
                    }
                }
            }

            // Panic / Urge Rescue always accessible
            item {
                Spacer(modifier = Modifier.height(4.dp))
                PanicButton()
            }
        }

        if (state.showAddDialog) {
            AddStreakDialog(
                onDismiss = { viewModel.hideAddDialog() },
                onCreate = { name, emoji, wallpaper ->
                    viewModel.createStreak(name, emoji, wallpaper)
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
fun StreakCard(
    streak: Streak,
    consistency: com.focusforge.domain.streak.StreakManager.ConsistencySummary?,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onCheckIn: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onToggleWallpaper: () -> Unit
) {
    val today = LocalDate.now()
    val checkedInToday = streak.lastCheckIn == today

    Card(
        onClick = onSelect,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = streak.emoji, fontSize = 36.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = streak.name, fontWeight = FontWeight.SemiBold)
                    val consistencyText = consistency?.let {
                        " · 30d: ${it.rolling30DayCount}/30 · All-time: ${it.totalCheckInDays}d"
                    }.orEmpty()
                    Text(
                        text = "Best: ${streak.bestCount}d$consistencyText" +
                            if (streak.showOnWallpaper) " · Wallpaper" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${streak.currentCount}",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "days",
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
                    FilledTonalButton(
                        onClick = onCheckIn,
                        enabled = !checkedInToday,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (checkedInToday) Icons.Default.CheckCircle else Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (checkedInToday) "Checked In" else "Check In")
                    }
                    IconButton(onClick = onToggleWallpaper) {
                        Icon(
                            if (streak.showOnWallpaper) Icons.Default.Wallpaper else Icons.Default.Image,
                            contentDescription = "Toggle wallpaper",
                            tint = if (streak.showOnWallpaper) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onReset) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Reset",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeatmapCalendar(data: Map<LocalDate, Boolean>) {
    val today = LocalDate.now()
    val monthStart = today.withDayOfMonth(1)
    val daysInMonth = today.month.length(today.isLeapYear)
    val firstDayOfWeek = monthStart.dayOfWeek.value % 7

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("S", "M", "T", "W", "T", "F", "S").forEach {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(36.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))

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
                                isToday -> MaterialTheme.colorScheme.primaryContainer
                                isFuture -> Color.Transparent
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${date.dayOfMonth}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isChecked -> MaterialTheme.colorScheme.onPrimary
                            isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                            isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PanicButton() {
    var activeRescue by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!activeRescue) {
                Text(
                    text = "Feeling an urge or craving?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Most urges peak and pass within 3 minutes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { activeRescue = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.FrontHand, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Panic Rescue", fontWeight = FontWeight.Bold)
                }
            } else {
                BreathingExercise(onDone = { activeRescue = false })
            }
        }
    }
}

@Composable
fun BreathingExercise(onDone: () -> Unit) {
    val quotes = remember {
        listOf(
            "This urge will pass. Cravings are temporary waves.",
            "You didn't build this consistency just to hand it back for 5 minutes of scrolling.",
            "Discipline is choosing between what you want now and what you want most.",
            "Drink a glass of cold water and step away from the phone for 2 minutes.",
            "Your future self is cheering for you right now."
        )
    }
    val quote = remember { quotes.random() }

    var secondsElapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            secondsElapsed++
        }
    }

    // 12s cycle: 4s inhale, 4s hold, 4s exhale
    val cycleSec = secondsElapsed % 12
    val phaseText = when {
        cycleSec < 4 -> "Breathe In (${4 - cycleSec}s)"
        cycleSec < 8 -> "Hold (${8 - cycleSec}s)"
        else -> "Breathe Out (${12 - cycleSec}s)"
    }
    val targetScale = when {
        cycleSec < 4 -> 1.25f
        cycleSec < 8 -> 1.25f
        else -> 0.85f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(900),
        label = "breathScale"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Urge Surf Timer · ${secondsElapsed / 60}:${"%02d".format(secondsElapsed % 60)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .size(110.dp)
                .scale(animatedScale)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = phaseText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Text(
                text = "\"$quote\"",
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        OutlinedButton(onClick = onDone) {
            Text("Urge Passed - Close")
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
        title = { Text("Streak Wallpaper Studio") },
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
                            .clip(RoundedCornerShape(14.dp))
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
                    FilledTonalButton(
                        onClick = { onApply(WallpaperTarget.LOCK_SCREEN) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Lock Screen")
                    }
                    OutlinedButton(
                        onClick = { onApply(WallpaperTarget.BOTH) },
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
fun AddStreakDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var showOnWallpaper by remember { mutableStateOf(true) }
    val emojis = listOf("🔥", "💪", "🧘", "📚", "🏃", "💧", "🚫", "✨", "🧠", "❤️", "🌱", "⭐")
    var selectedEmoji by remember { mutableStateOf("🔥") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Streak") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("What are you tracking?") },
                    placeholder = { Text("e.g. No Instagram, Gym, Reading...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Pick an icon", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(emojis) { emoji ->
                        FilterChip(
                            selected = selectedEmoji == emoji,
                            onClick = { selectedEmoji = emoji },
                            label = { Text(emoji, fontSize = 20.sp) }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = showOnWallpaper,
                        onCheckedChange = { showOnWallpaper = it }
                    )
                    Text("Show on lock screen wallpaper")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim(), selectedEmoji, showOnWallpaper) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
