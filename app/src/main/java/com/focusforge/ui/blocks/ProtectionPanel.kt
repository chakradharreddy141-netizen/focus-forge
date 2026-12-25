package com.focusforge.ui.blocks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.ui.personality.choicePlan
import com.focusforge.domain.engine.Profile
import com.focusforge.domain.engine.schedule
import com.focusforge.domain.engine.RuleSchedule
import com.focusforge.domain.engine.lockedAt
import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.model.BlockType
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.ui.components.ForgeCard
import com.focusforge.util.DeviceOptimizationHelper
import java.time.ZonedDateTime

private val BlockRule.displayName get() = appName + " · " + when (blockType) {
    BlockType.FULL_APP -> "whole app"
    BlockType.TIME_BUDGET -> "daily limit"
    BlockType.FEATURE_ONLY -> featureTargets.joinToString { it.name.lowercase().replace('_', ' ') }
}

@Composable
internal fun ProtectionPanel(state: BlocksUiState, vm: BlocksViewModel) {
    val context = LocalContext.current
    val connected by BlockAccessibilityService.isRunningFlow.collectAsStateWithLifecycle()
    var passes by remember { mutableStateOf(vm.activePasses()) }
    var usage by remember { mutableStateOf(DeviceOptimizationHelper.hasUsageStatsPermission(context)) }
    var access by remember { mutableStateOf(DeviceOptimizationHelper.isAccessibilityEnabled(context)) }
    var overlay by remember { mutableStateOf(DeviceOptimizationHelper.canDrawOverlays(context)) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    fun refresh() {
        passes = vm.activePasses()
        usage = DeviceOptimizationHelper.hasUsageStatsPermission(context)
        access = DeviceOptimizationHelper.isAccessibilityEnabled(context)
        overlay = DeviceOptimizationHelper.canDrawOverlays(context)
        now = ZonedDateTime.now()
    }
    LifecycleResumeEffect(Unit) { refresh(); onPauseOrDispose { } }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(if (passes.isEmpty()) 15000L else 1000L)
            passes = vm.activePasses()
            now = ZonedDateTime.now()
        }
    }
    var check by remember { mutableStateOf(false) }
    var scheduling by remember { mutableStateOf(false) }
    val rules = state.rules.filter { it.isEnabled }
    val due = rules.filter { it.lockedAt(now.toInstant()) || BlockRuleEngine.isWithinSchedule(
        it.scheduleStart, it.scheduleEnd, it.daysOfWeek, now.toLocalTime(), now.dayOfWeek) }
    val budgetMissing = !usage && rules.any { it.blockType == BlockType.TIME_BUDGET }
    val title = when {
        rules.isEmpty() -> "Choose an app below"
        !access -> "Blocking off · Enable accessibility"
        !connected -> "Blocking off · Service disconnected"
        !overlay -> "Setup incomplete · Allow overlays"
        budgetMissing -> "Limits need usage access"
        due.isEmpty() -> "Outside scheduled hours"
        else -> "Blocker connected"
    }
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            val ready = access && connected && overlay && !budgetMissing
            val status = when {
                rules.isEmpty() || (ready && due.isEmpty()) -> MaterialTheme.colorScheme.onSurfaceVariant
                !ready -> MaterialTheme.colorScheme.primary
                MaterialTheme.colorScheme.surface.run { red + green + blue } < 1.5f -> androidx.compose.ui.graphics.Color(0xff83dabe)
                else -> androidx.compose.ui.graphics.Color(0xff176653)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Canvas(Modifier.size(16.dp)) {
                    drawCircle(status.copy(.48f), style = Stroke(1.dp.toPx()))
                    drawCircle(status, size.minDimension * .25f)
                }
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            if (rules.any { it.scheduleStart != null }) DayStrip(rules, now, status) { scheduling = true }
            Spacer(Modifier.height(5.dp))
            val plan = context.choicePlan()
            if (plan != null && now.toLocalDate() in plan.start..plan.end) {
                Text("Pause plan · ${plan.label} · Edit in Insights", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            if (passes.isNotEmpty()) passes.forEach { pass ->
                val parts = pass.key.split(":", limit = 3)
                val label = rules.firstOrNull { it.packageName == parts[1] }?.appName ?: parts[1]
                val feature = parts.getOrNull(2)?.let { " · " + it.lowercase() }.orEmpty()
                val secs = ((pass.expiresAt - now.toInstant().toEpochMilli() + 999) / 1000).coerceAtLeast(0)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$label$feature · %d:%02d".format(secs / 60, secs % 60), Modifier.weight(1f))
                    TextButton(onClick = { vm.endPass(pass); refresh() }) { Text("End pass") }
                }
            }
            Text(if (rules.isEmpty()) "Tap + for other apps or daily limits." else "Scheduled now · ${due.size} of ${rules.size}",
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { refresh(); check = true }) { Text(if (access && connected && overlay && !budgetMissing && due.isNotEmpty()) "Test blocking" else "Check setup") }
                if (rules.isNotEmpty()) TextButton(onClick = { scheduling = true }) { Text("Schedules") }
            }
        }
    }
    if (check) AlertDialog(onDismissRequest = { check = false }, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Accessibility · " + if (access) "allowed" else "off")
                Text("Service · " + if (connected) "connected" else "disconnected")
                Text("Display over apps · " + if (overlay) "allowed" else "off")
                rules.forEach { rule ->
                    Text(rule.displayName + " · " + when {
                        rule.lockedAt(now.toInstant()) -> "locked"
                        rule in due -> "in schedule"
                        else -> "outside schedule"
                    })
                }
                Text(when {
                    !access -> "Open settings and turn on FocusForge in Accessibility. Return here to recheck."
                    !connected -> "Switch FocusForge off and on in Accessibility, then recheck."
                    !overlay -> "Allow FocusForge to display over other apps, then recheck."
                    budgetMissing -> "Grant usage access so daily limits can count time in each app."
                    due.isEmpty() -> "Choose an app and schedule it for the current time before testing."
                    else -> "Open ${due.first().displayName}. Check for a redirect or block screen. A temporary pass or unused daily allowance may still allow access."
                })
            }
        }, confirmButton = {
            TextButton(onClick = {
                when {
                    !access || !connected -> DeviceOptimizationHelper.openAccessibilitySettings(context)
                    !overlay -> DeviceOptimizationHelper.openOverlaySettings(context)
                    budgetMissing -> DeviceOptimizationHelper.openUsageAccessSettings(context)
                    else -> check = false
                }
            }) { Text(if (!access || !connected || !overlay || budgetMissing) "Open settings" else "Done") }
        }, dismissButton = { TextButton(onClick = { refresh() }) { Text("Recheck") } })
    if (scheduling) {
        val existing = remember { rules.singleOrNull()?.takeIf { it.scheduleStart != null && it.scheduleEnd != null } }
        var profile by remember { mutableStateOf(Profile.STUDY) }
        var custom by remember { mutableStateOf(existing != null) }
        var from by remember { mutableStateOf(existing?.scheduleStart ?: java.time.LocalTime.of(9, 0)) }
        var until by remember { mutableStateOf(existing?.scheduleEnd ?: java.time.LocalTime.of(17, 0)) }
        var weekdays by remember { mutableStateOf(existing?.daysOfWeek?.takeIf { it.isNotEmpty() } ?: java.time.DayOfWeek.entries.toSet()) }
        var choosing by remember { mutableStateOf<Int?>(null) }
        choosing?.let { index ->
            EditTime(if (index == 0) from else until, index == 0, { choosing = null }) { value ->
                if (index == 0) from = value else until = value
                choosing = null
            }
        }
        val valid = !custom || (from != until && weekdays.isNotEmpty())
        var selected by remember { mutableStateOf(listOf<BlockRule>()) }
        AlertDialog(onDismissRequest = { scheduling = false }, title = { Text("Set a schedule") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Profile.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().clickable { custom = false; profile = option }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(!custom && profile == option, { custom = false; profile = option })
                        Column {
                            Text(option.label, fontWeight = FontWeight.Bold)
                            Text(option.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { custom = true }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(custom, { custom = true })
                    Text("My hours", fontWeight = FontWeight.Bold)
                }
                if (custom) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(from, until).forEachIndexed { i, time ->
                            OutlinedButton(onClick = { choosing = i }) { Text(if (i == 0) "From $time" else "To $time") }
                        }
                    }
                    Text("Starts on", style = MaterialTheme.typography.labelMedium)
                    java.time.DayOfWeek.entries.chunked(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 3 else 4).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEach { day ->
                                FilterChip(day in weekdays, {
                                    weekdays = if (day in weekdays) weekdays - day else weekdays + day
                                }, { Text(day.name.take(3).lowercase().replaceFirstChar { it.uppercase() }) },
                                    Modifier.weight(1f))
                            }
                        }
                    }
                    if (!valid) Text("Choose a start day and two different times.", color = MaterialTheme.colorScheme.error)
                    else if (from > until) Text("Ends the next day.", style = MaterialTheme.typography.bodySmall)
                }
                val accent = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.onSurface.copy(.14f)
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    val start = ((if (custom) from else profile.start)?.toSecondOfDay() ?: 0) / 86400f
                    val end = ((if (custom) until else profile.end)?.toSecondOfDay() ?: 86400) / 86400f
                    drawRect(track)
                    fun span(a: Float, b: Float) = drawRect(accent,
                        androidx.compose.ui.geometry.Offset(a * size.width, 0f),
                        androidx.compose.ui.geometry.Size((b-a) * size.width, size.height))
                    if (start < end) span(start, end) else { span(0f, end); span(start, 1f) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("00", "06", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
                }
                Text("Replaces the schedule on selected rules. All day keeps blocking enabled around the clock.",
                    Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodySmall)
                rules.forEach { rule ->
                    val editable = !rule.lockedAt(now.toInstant())
                    val checked = rule in selected
                    fun toggle() { selected = selected.filterNot { it.id == rule.id } + if (checked) emptyList() else listOf(rule) }
                    Row(Modifier.fillMaxWidth().clickable(enabled = editable) { toggle() },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, { toggle() }, enabled = editable)
                        Column {
                            Text(rule.displayName)
                            Text(when {
                                !editable -> "Locked"
                                rule.scheduleStart == null -> "All day"
                                else -> "${rule.scheduleStart} – ${rule.scheduleEnd} · " +
                                    rule.daysOfWeek.sorted().joinToString(" ") { it.name.take(2) }
                            }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }, confirmButton = {
            Button(enabled = valid && selected.isNotEmpty() && rules.containsAll(selected), onClick = {
                vm.applyProfile(selected, if (custom) RuleSchedule("Custom", from, until, weekdays) else profile.schedule())
                scheduling = false
            }) { Text("Apply (${selected.size})") }
        }, dismissButton = { TextButton(onClick = { scheduling = false }) { Text("Cancel") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTime(initial: java.time.LocalTime, start: Boolean, cancel: () -> Unit,
                     save: (java.time.LocalTime) -> Unit) {
    val time = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(onDismissRequest = cancel,
        title = { Text(if (start) "Start time" else "End time") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                TimeInput(state = time)
                Text("24-hour clock", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button({ save(java.time.LocalTime.of(time.hour, time.minute)) }) { Text("Set time") } },
        dismissButton = { TextButton(cancel) { Text("Cancel") } })
}

@Composable
private fun DayStrip(rules: List<BlockRule>, now: ZonedDateTime,
                     accent: androidx.compose.ui.graphics.Color, edit: () -> Unit) {
    val active = remember(rules, now.toLocalDate()) {
        // One mark per quarter-hour. Overnight rules use the day they started on.
        List(96) { i ->
            val time = java.time.LocalTime.ofSecondOfDay(i * 900L)
            rules.count { rule ->
                rule.lockedAt(now.toLocalDate().atTime(time).atZone(now.zone).toInstant()) ||
                    BlockRuleEngine.isWithinSchedule(rule.scheduleStart, rule.scheduleEnd,
                        rule.daysOfWeek, time, now.dayOfWeek)
            }
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit schedules", onClick = edit)
        .padding(top = 10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            val step = size.width / active.size
            active.forEachIndexed { i, count ->
                val x = (i + .5f) * step
                val h = if (count == 0) .12f else .28f + .54f * count / rules.size
                drawLine(if (count == 0) ink.copy(.25f) else accent, Offset(x, size.height * .9f),
                    Offset(x, size.height * (.9f - h)), step * .63f, StrokeCap.Round)
            }
            val x = size.width * (now.toLocalTime().toSecondOfDay() / 86400f)
            drawLine(ink, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}
