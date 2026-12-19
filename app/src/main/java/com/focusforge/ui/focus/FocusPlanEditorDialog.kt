package com.focusforge.ui.focus

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.model.AppIntentCategory
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.domain.model.FocusPlan
import com.focusforge.domain.timer.AmbientSound
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt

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
                                        .clickable { days = if (selected) days - d else days + d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = d.getDisplayName(TextStyle.NARROW, LocalConfiguration.current.locales[0]),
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
                        title, emoji, isPomodoro, durationMinutes,
                        if (useSchedule) LocalTime.of(startHour, startMinute) else null,
                        if (useSchedule) LocalTime.of(endHour, endMinute) else null,
                        days.ifEmpty { DayOfWeek.entries.toSet() },
                        blockMode, selectedPkgs.toList(), ambientSound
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
