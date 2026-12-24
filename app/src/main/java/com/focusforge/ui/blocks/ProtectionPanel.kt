package com.focusforge.ui.blocks

import androidx.compose.foundation.clickable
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
import com.focusforge.domain.engine.Profile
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
    var access by remember { mutableStateOf(false) }
    var overlay by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    fun refresh() {
        access = DeviceOptimizationHelper.isAccessibilityEnabled(context)
        overlay = DeviceOptimizationHelper.canDrawOverlays(context)
        now = ZonedDateTime.now()
    }
    LifecycleResumeEffect(Unit) { refresh(); onPauseOrDispose { } }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(15000); now = ZonedDateTime.now() }
    }
    var check by remember { mutableStateOf(false) }
    var scheduling by remember { mutableStateOf(false) }
    val rules = state.rules.filter { it.isEnabled }
    val due = rules.filter { it.lockedAt(now.toInstant()) || BlockRuleEngine.isWithinSchedule(
        it.scheduleStart, it.scheduleEnd, it.daysOfWeek, now.toLocalTime(), now.dayOfWeek) }
    val title = when {
        rules.isEmpty() -> "Choose an app below"
        !access -> "Blocking off · Enable accessibility"
        !connected -> "Blocking off · Service disconnected"
        !overlay -> "Setup incomplete · Allow overlays"
        due.isEmpty() -> "Outside scheduled hours"
        else -> "Blocker connected"
    }
    ForgeCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(if (rules.isEmpty()) "Tap + for other apps or daily limits." else "Scheduled now · ${due.size} of ${rules.size}",
                style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { refresh(); check = true }) { Text(if (access && connected && overlay) "Test blocking" else "Check setup") }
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
                    due.isEmpty() -> "Choose an app and schedule it for the current time before testing."
                    else -> "Open ${due.first().displayName}. Check for a redirect or block screen. A temporary pass or unused daily allowance may still allow access."
                })
            }
        }, confirmButton = {
            TextButton(onClick = {
                when {
                    !access || !connected -> DeviceOptimizationHelper.openAccessibilitySettings(context)
                    !overlay -> DeviceOptimizationHelper.openOverlaySettings(context)
                    else -> check = false
                }
            }) { Text(if (!access || !connected || !overlay) "Open settings" else "Done") }
        }, dismissButton = { TextButton(onClick = { refresh() }) { Text("Recheck") } })
    if (scheduling) {
        var profile by remember { mutableStateOf(Profile.STUDY) }
        var selected by remember { mutableStateOf(listOf<BlockRule>()) }
        AlertDialog(onDismissRequest = { scheduling = false }, title = { Text("Set a schedule") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Profile.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().clickable { profile = option }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(profile == option, { profile = option })
                        Column {
                            Text(option.label, fontWeight = FontWeight.Bold)
                            Text(option.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                val accent = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.onSurface.copy(.14f)
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    val start = (profile.start?.toSecondOfDay() ?: 0) / 86400f
                    val end = (profile.end?.toSecondOfDay() ?: 86400) / 86400f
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
                    fun toggle() { selected = if (checked) selected - rule else selected + rule }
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
            Button(enabled = selected.isNotEmpty() && rules.containsAll(selected), onClick = {
                vm.applyProfile(selected, profile)
                scheduling = false
            }) { Text("Apply (${selected.size})") }
        }, dismissButton = { TextButton(onClick = { scheduling = false }) { Text("Cancel") } })
    }
}
