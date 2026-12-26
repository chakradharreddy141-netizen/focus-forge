package com.focusforge.ui.home

import com.focusforge.domain.analytics.Evidence
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.focusforge.domain.engine.*
import com.focusforge.domain.model.*
import com.focusforge.ui.*
import com.focusforge.ui.blocks.displayName
import com.focusforge.ui.components.tactile
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

@Composable
internal fun DayWindow(state: HomeUiState, plan: DailyPlan, protection: Protection,
                       open: () -> Unit, edit: (Long) -> Unit, journey: () -> Unit) {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LifecycleResumeEffect(Unit) { now = ZonedDateTime.now(); onPauseOrDispose {} }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60000L - System.currentTimeMillis() % 60000L + 75L)
            now = ZonedDateTime.now()
        }
    }
    val checks = ruleChecks(state.rules)
    val issues = checks.filterValues { it.status(now.toInstant().toEpochMilli()) in setOf(Evidence.UNAVAILABLE, Evidence.FAILED) }
    val chosen = remember(state.rules, plan.trigger, issues.keys, now.toEpochSecond() / 60) {
        state.rules.sortedByDescending { rule ->
            val profile = plan.trigger.routine()
            (if (rule.id in issues) 32 else 0) +
                (if (rule.lockedAt(now.toInstant()) || BlockRuleEngine.isWithinSchedule(
                    rule.scheduleStart, rule.scheduleEnd, rule.daysOfWeek, now.toLocalTime(), now.dayOfWeek)) 16 else 0) +
                (if (profile.start != null && rule.scheduleStart == profile.start && rule.scheduleEnd == profile.end) 8 else 0) +
                (if (rule.scheduleStart != null) 4 else 0) +
                (if (rule.blockType == BlockType.FEATURE_ONLY) 2 else 0)
        }.firstOrNull()
    }
    val evidence = checks[chosen?.id]?.status(now.toInstant().toEpochMilli())
    val issue = evidence == Evidence.UNAVAILABLE || evidence == Evidence.FAILED
    val dates = now.toLocalDate()
    val due = chosen?.let { it.lockedAt(now.toInstant()) || BlockRuleEngine.isWithinSchedule(
        it.scheduleStart, it.scheduleEnd, it.daysOfWeek, now.toLocalTime(), now.dayOfWeek) } == true
    val next = chosen?.nextBoundary(now)
    val boundary = next?.format(DateTimeFormatter.ofPattern(if (next.toLocalDate() == dates) "HH:mm" else "EEE HH:mm"))
    val limit = chosen?.blockType == BlockType.TIME_BUDGET && !state.hasUsagePermission
    val ready = protection == Protection.READY && !limit
    val dark = plan.trigger == Trigger.NIGHT || chosen?.routineLabel() == "Wind down" || now.hour !in 6..17
    val ink = if (dark) Color(0xFF161D37) else Color(0xFF103B3D)
    val light = if (dark) Color(0xFFFFD69E) else Color(0xFFABEAD4)
    val title = when {
        state.activeRuleCount == 0 -> "Choose a distraction"
        evidence == Evidence.UNAVAILABLE -> "App unavailable"
        evidence == Evidence.FAILED -> "Check this rule"
        !ready -> if (limit) "Allow usage access" else protection.title
        chosen == null -> "Website rules"
        chosen.lockedAt(now.toInstant()) -> "Strict lock"
        !due -> if (boundary != null) "Starts $boundary" else "Outside hours"
        boundary != null -> "Until $boundary"
        chosen.blockType == BlockType.TIME_BUDGET -> "Daily limit"
        else -> "All day"
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(ink)) {
        Box(Modifier.fillMaxWidth()) {
            Sky(dark, light, Modifier.matchParentSize())
            Column(Modifier.padding(start = 21.dp, end = 16.dp, top = 22.dp, bottom = 57.dp)
                .fillMaxWidth(.78f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (state.activeRuleCount == 0) "PROTECT" else
                    if (issue) "NEEDS ATTENTION" else if (!ready) "SETUP NEEDED" else chosen?.routineLabel()?.uppercase() ?: "WEB",
                    color = light, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                AnimatedContent(title, label = "Schedule boundary") {
                    Text(it, color = Color.White, fontSize = if (issue) 27.sp else 31.sp, lineHeight = 35.sp, fontFamily = FontFamily.Serif)
                }
                Text(chosen?.displayName ?: if (state.activeRuleCount == 0) "Pick a feed, app or site."
                    else "See your saved sites in Protect.", color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            val detail = when {
                state.activeRuleCount == 0 -> "Keep the parts you need. Pause the rest."
                evidence == Evidence.UNAVAILABLE -> "Install or enable ${chosen?.appName} to use this rule."
                evidence == Evidence.FAILED -> "You reported a missed block. Check the rule before relying on it."
                !ready -> if (limit) "Time limits need Android usage access." else protection.detail
                chosen?.lockedAt(now.toInstant()) == true -> boundary?.let { "Lock ends $it" } ?: "No temporary passes"
                chosen?.scheduleStart != null && chosen.scheduleEnd != null ->
                    "${chosen.scheduleStart} – ${chosen.scheduleEnd}  ·  " + dayNames(chosen.daysOfWeek)
                else -> "Service connected  ·  ${state.activeRuleCount} enabled"
            }
            Text(detail, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (ready && evidence != null && !issue) {
                Text("Connected  ·  ${evidence.label}", color = light, style = MaterialTheme.typography.labelMedium)
            }
            if (state.extraNight != null && state.rules.any { it.blockType != BlockType.FEATURE_ONLY }) {
                Text("Extra hold for whole apps · ${state.extraNight}", color = light, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                val verify = !ready || issue || (due && evidence != null && evidence != Evidence.CONFIRMED)
                val canEdit = ready && chosen != null && !chosen.lockedAt(now.toInstant())
                Button({
                    when {
                        verify && chosen != null -> edit(CHECK_RULES)
                        canEdit -> edit(checkNotNull(chosen).id)
                        else -> open()
                    }
                }, Modifier.tactile(), colors = ButtonDefaults.buttonColors(containerColor = light, contentColor = ink)) {
                    Text(when {
                        issue -> "Review rule"
                        !ready -> "Set up"
                        verify -> "Test rule"
                        canEdit -> "Edit hours"
                        else -> "Open Protect"
                    })
                }
                if (canEdit && verify && !issue) TextButton({ edit(checkNotNull(chosen).id) }) { Text("Edit hours", color = Color.White) }
                else if (state.activeRuleCount > 1 || verify || canEdit)
                    TextButton(open) { Text(if (state.activeRuleCount > 1) "All rules (${state.activeRuleCount})" else "Protect", color = Color.White) }
            }
        }
    }
    val exits = state.events.count { it.eventType == BehaviorEventType.URGE_RESISTED &&
        it.timestamp.atZone(now.zone).toLocalDate() == dates }
    val redirects = state.events.count { it.eventType == BehaviorEventType.AUTO_REDIRECT &&
        it.timestamp.atZone(now.zone).toLocalDate() == dates }
    if (exits + redirects == 0 && state.todayBlockedCount == 0) return
    Surface(onClick = journey, color = Color.Transparent, modifier = Modifier.fillMaxWidth().tactile()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text("Today", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(if (exits + redirects == 0 && state.todayBlockedCount == 0) "No blocks recorded yet" else
                buildList {
                    if (state.todayBlockedCount > 0) add("${state.todayBlockedCount} blocked")
                    if (exits > 0) add("You left $exits " + if (exits == 1) "time" else "times")
                    if (redirects > 0) add("$redirects stopped automatically")
                }.joinToString("  ·  "),
                style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun dayNames(days: Set<DayOfWeek>) = when {
    days.isEmpty() || days.size == 7 -> "Every day"
    days == Profile.WORK.days -> "Weekdays"
    else -> days.sorted().joinToString(" ") { it.name.take(2).lowercase().replaceFirstChar(Char::uppercase) }
}

@Composable
private fun Sky(night: Boolean, sun: Color, modifier: Modifier) {
    val ink = if (night) Color(0xFF161D37) else Color(0xFF103B3D)
    val glow = if (night) Color(0xFF9A6F99) else Color(0xFF468F83)
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(night) { reveal.animateTo(1f, tween(1050, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val radius = min(w * .077f, h * .17f)
        val point = Offset(w * .837f, h * (.63f - .30f * reveal.value))
        drawRect(Brush.radialGradient(listOf(glow, ink), Offset(w * .91f, h * .93f), w * .8f))
        repeat(29) { i ->
            val x = ((i * 47 + 13) % 97) / 97f
            val y = ((i * 53 + 17) % 103) / 103f
            if (x > .7f || y > .78f) drawCircle(Color.White.copy(.48f), (.55f + i % 3 * .21f).dp.toPx(), Offset(x*w,y*h))
        }
        drawCircle(sun.copy(.16f),radius*1.4f, point,style = Stroke(1.dp.toPx()))
        drawCircle(sun.copy(.08f),radius*1.8f,point,style = Stroke(1.dp.toPx()))
        drawCircle(sun,radius,point)
        repeat(4) { band ->
            val ridge = Path().apply {
                moveTo(0f,h)
                for (i in 0..72) {
                    val x = i / 72f
                    val wave = sin(x * 10f + band * 1.71f) * .055f + sin(x * 19f + band) * .023f
                    lineTo(w*x, h * (.805f + band * .05f + wave - .08f*x*x + .055f*(1-reveal.value)))
                }
                lineTo(w,h)
                close()
            }
            drawPath(ridge, androidx.compose.ui.graphics.lerp(glow, ink, .25f * (band + 1)))
        }
    }
}
