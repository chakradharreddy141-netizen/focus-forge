package com.focusforge.ui.blocks

import com.focusforge.ui.ruleChecks
import com.focusforge.ui.label
import com.focusforge.domain.analytics.Evidence
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.focusforge.domain.engine.routineLabel
import com.focusforge.domain.engine.nextBoundary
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

internal val BlockRule.displayName get() = appName + " · " + when (blockType) {
    BlockType.FULL_APP -> "whole app"
    BlockType.TIME_BUDGET -> "daily limit"
    BlockType.FEATURE_ONLY -> featureTargets.joinToString { it.name.lowercase().replace('_', ' ').replaceFirstChar { ch -> ch.uppercase() } }
}

@Composable
internal fun ProtectionPanel(state: BlocksUiState, vm: BlocksViewModel, request: Long?, consumed: () -> Unit) {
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
    var check by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var testing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var started by androidx.compose.runtime.saveable.rememberSaveable { mutableLongStateOf(0L) }
    var scheduling by remember { mutableStateOf(false) }
    val rules = state.rules.filter { it.isEnabled }
    val checks = ruleChecks(rules)
    val health = checks.mapValues { it.value.status(now.toInstant().toEpochMilli()) }
    val warning = rules.firstOrNull { health[it.id] == Evidence.UNAVAILABLE || health[it.id] == Evidence.FAILED }
    var requested by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(request, state.loaded) {
        if (!state.loaded) return@LaunchedEffect
        if (request == com.focusforge.ui.CHECK_RULES) {
            check = true
            consumed()
        } else if (request != null) {
            requested = request
            scheduling = rules.any { it.id == request && !it.lockedAt(now.toInstant()) }
            consumed()
        }
    }
    val due = rules.filter { it.lockedAt(now.toInstant()) || BlockRuleEngine.isWithinSchedule(
        it.scheduleStart, it.scheduleEnd, it.daysOfWeek, now.toLocalTime(), now.dayOfWeek) }
    val budgetMissing = !usage && rules.any { it.blockType == BlockType.TIME_BUDGET }
    val ready = access && connected && overlay && !budgetMissing
    val title = when {
        warning != null -> "${warning.appName} · ${health.getValue(warning.id).label}"
        !access -> "Accessibility is off"
        !connected -> "Reconnect the service"
        !overlay -> "Allow display over apps"
        budgetMissing -> "Limits need usage access"
        rules.isEmpty() -> "Choose an app"
        due.isEmpty() -> "Outside your hours"
        rules.size == 1 -> "Connected · " + health.getValue(rules.first().id).label
        else -> "Connected · ${health.values.count { it == Evidence.CONFIRMED }} of ${rules.size} tested"
    }
    val names = rules.map { it.routineLabel() }.distinct()
    val next = rules.mapNotNull { rule -> rule.nextBoundary(now)?.let { rule to it } }.minByOrNull { it.second }
    val heading = when {
        rules.isEmpty() -> "Start small"
        names.size == 1 -> names.first()
        else -> "Your routines"
    }
    val dark = MaterialTheme.colorScheme.surface.let { it.red + it.green + it.blue < 1.5f }
    val start = when {
        !dark -> if (ready) Color(0xffd5ede6) else Color(0xffffe6d0)
        !ready || warning != null -> Color(0xff472b27)
        names.singleOrNull() == "Wind down" -> Color(0xff292b50)
        else -> Color(0xff143f3a)
    }
    val status = when {
        !ready || warning != null -> MaterialTheme.colorScheme.primary
        dark -> Color(0xff89e1cb)
        else -> Color(0xff155c51)
    }
    val top by androidx.compose.animation.animateColorAsState(start, label = "Connection")
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(top, MaterialTheme.colorScheme.surface)))
            .padding(horizontal = 18.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(12.dp)) {
                    drawCircle(status.copy(.6f), style = Stroke(1.dp.toPx()))
                    drawCircle(status, size.minDimension * .23f)
                }
                Text(if (rules.isEmpty()) "No app rules yet" else title, style = MaterialTheme.typography.labelLarge, color = status)
            }
            Spacer(Modifier.height(5.dp))
            Text(heading, fontFamily = FontFamily.Serif, fontSize = 30.sp, lineHeight = 35.sp)
            if (rules.isNotEmpty()) {
                if (warning != null) Text(if (health[warning.id] == Evidence.UNAVAILABLE)
                    "This rule is saved. Install or enable the app to use it."
                    else "You reported a missed block. Try the rule again.", style = MaterialTheme.typography.bodyMedium)
                val summary = rules.singleOrNull()?.let { it.displayName } ?: "${due.size} of ${rules.size} scheduled now"
                Text(summary, style = MaterialTheme.typography.bodyMedium)
                if (next != null) {
                    val (rule, boundary) = next
                    val fmt = if (boundary.toLocalDate() == now.toLocalDate()) "HH:mm" else "EEE HH:mm"
                    val label = if (rule in due) "until" else "from"
                    Text("${rule.appName} scheduled $label ${boundary.format(java.time.format.DateTimeFormatter.ofPattern(fmt))}",
                        style = MaterialTheme.typography.bodySmall)
                    DayStrip(rules, now, status) { requested = null; scheduling = true }
                }
            }
            state.nightHold?.let { hours ->
                if (rules.any { it.blockType != BlockType.FEATURE_ONLY })
                    Text("Extra night hold · $hours · whole apps and limits", style = MaterialTheme.typography.bodySmall)
            }
            val plan = context.choicePlan()
            if (plan != null && now.toLocalDate() in plan.start..plan.end &&
                rules.any { !it.isStrictMode && !it.lockedAt(now.toInstant()) &&
                    (it.blockType != BlockType.FEATURE_ONLY || !state.instantFeatureBlock) }) {
                Text("Pause plan · ${plan.label}", style = MaterialTheme.typography.bodySmall, color = status)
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
            if (rules.isEmpty()) {
                Text("Pick a feed below or add a whole app with its own hours.", style = MaterialTheme.typography.bodyMedium)
                Button({ vm.showAddRuleDialog() }, Modifier.padding(top = 10.dp)) { Text("Choose an app") }
            } else {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { refresh(); check = true }) { Text(if (ready) "Check rules" else "Set up") }
                    TextButton(onClick = { requested = null; scheduling = true }) { Text("Edit hours") }
                }
            }
        }
    }
    if (check) AlertDialog(onDismissRequest = { check = false; testing = null },
        title = { Text(if (ready) "Check protection" else title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ready && rules.isNotEmpty()) {
                    Text("Test one rule at a time. Confirm what you saw. Results last seven days on this phone.",
                        style = MaterialTheme.typography.bodyMedium)
                    rules.sortedByDescending { it.id == testing }.forEach { rule ->
                        val probe = checks.getValue(rule.id)
                        HorizontalDivider()
                        Text(rule.displayName, fontWeight = FontWeight.Bold)
                        Text(if (rule in due) "Scheduled now" else "Outside scheduled hours", style = MaterialTheme.typography.labelMedium)
                        Text(health.getValue(rule.id).label, color = MaterialTheme.colorScheme.primary)
                        if (!probe.available) {
                            Text("Install or enable ${rule.appName}, then return here.", style = MaterialTheme.typography.bodySmall)
                        } else if (rule in due) {
                            if (testing == rule.id) {
                                val seen = probe.lastSignal >= started
                                Text(if (seen) "Did FocusForge stop the distraction?" else "No new block detected. Check the time, limits and any active pass.")
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(enabled = seen, onClick = {
                                        probe.confirm(true); testing = null; refresh()
                                    }) { Text("It worked") }
                                    TextButton(onClick = {
                                        probe.confirm(false); testing = null; refresh()
                                    }) { Text("Missed it") }
                                }
                            } else if (rule.blockType == BlockType.FEATURE_ONLY) {
                                Text("Open the selected feed, then return here.", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = {
                                val launch = context.packageManager.getLaunchIntentForPackage(rule.packageName)
                                if (launch != null) {
                                    started = System.currentTimeMillis()
                                    testing = rule.id
                                    runCatching { context.startActivity(launch) }.onFailure { testing = null; refresh() }
                                }
                            }) { Text("Open ${rule.appName}") }
                        }
                    }
                    HorizontalDivider()
                    var minute by remember { mutableIntStateOf(now.hour * 60 + now.minute) }
                    val time = java.time.LocalTime.ofSecondOfDay(minute * 60L)
                    Text("Preview today at $time", style = MaterialTheme.typography.titleMedium)
                    Slider(minute.toFloat(), { minute = it.toInt() }, valueRange = 0f..1439f)
                    rules.forEach { rule ->
                        val on = rule.lockedAt(now.with(time).toInstant()) || BlockRuleEngine.isWithinSchedule(
                            rule.scheduleStart, rule.scheduleEnd, rule.daysOfWeek, time, now.dayOfWeek)
                        Text(rule.displayName + if (on) " · scheduled" else " · outside hours")
                    }
                    Text("Preview only. Passes, limits and permissions still apply.", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                }
                Text("Accessibility · " + if (access) "allowed" else "off")
                Text("Service · " + if (connected) "connected" else "disconnected")
                Text("Display over apps · " + if (overlay) "allowed" else "off")
                if (!ready) Text(when {
                    !access -> "Open settings and turn on FocusForge in Accessibility. Return here to recheck."
                    !connected -> "Switch FocusForge off and on in Accessibility, then recheck."
                    !overlay -> "Allow FocusForge to display over other apps, then recheck."
                    budgetMissing -> "Grant usage access so daily limits can count time in each app."
                    due.isEmpty() -> "Choose an app and schedule it for the current time before testing."
                    else -> "Check your saved rules."
                })
            }
        }, confirmButton = {
            TextButton(onClick = {
                when {
                    !access || !connected -> DeviceOptimizationHelper.openAccessibilitySettings(context)
                    !overlay -> DeviceOptimizationHelper.openOverlaySettings(context)
                    budgetMissing -> DeviceOptimizationHelper.openUsageAccessSettings(context)
                    else -> { check = false; testing = null }
                }
            }) { Text(if (!access || !connected || !overlay || budgetMissing) "Open settings" else "Done") }
        }, dismissButton = { TextButton(onClick = { refresh() }) { Text("Recheck") } })
    if (scheduling) {
        val existing = remember { rules.find { it.id == requested } ?: rules.singleOrNull() }
        var profile by remember { mutableStateOf(Profile.entries.firstOrNull {
            it.label == (existing?.routineLabel() ?: names.singleOrNull()) } ?: Profile.ALWAYS) }
        var custom by remember { mutableStateOf(existing?.routineLabel() == "My hours") }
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
        var selected by remember { mutableStateOf(listOfNotNull(existing?.takeUnless { it.lockedAt(now.toInstant()) })) }
        AlertDialog(onDismissRequest = { scheduling = false }, title = { Text("Choose hours") }, text = {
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
                Text("Replaces the schedule on selected rules. Everyday covers all 24 hours.",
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
