package com.focusforge.ui.personality

import android.content.Context
import com.focusforge.ui.dailyPlan
import com.focusforge.ui.Trigger
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.BehaviorEventType
import androidx.core.content.edit
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.focusforge.domain.analytics.*
import com.focusforge.domain.model.JournalMood
import java.time.*
import java.time.format.DateTimeFormatter

internal fun Context.choicePlan(): ChoicePlan? {
    val p = getSharedPreferences("quick-study", 0)
    val date = p.getString("choiceStart", null) ?: return null
    return runCatching {
        ChoicePlan(LocalDate.parse(date), p.getInt("choiceHour", -1),
            Replacement.valueOf(p.getString("choiceResponse", "").orEmpty()), p.getBoolean("choiceBrief", false))
    }.getOrNull()
}

private fun Context.storePlan(plan: ChoicePlan?) {
    getSharedPreferences("quick-study", 0).edit {
        putString("choiceStart", plan?.start?.toString()).putString("choiceResponse", plan?.response?.name)
        putInt("choiceHour", plan?.hour ?: -1).putBoolean("choiceBrief", plan?.brief ?: false)
    }
}

@Composable
internal fun ChoicePanel(review: ChoiceReview, today: LocalDate, openBlocks: () -> Unit, events: List<BehaviorEvent>, redirectsOnly: Boolean) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var saved by remember(today) { mutableStateOf(context.choicePlan()) }
    val current = saved?.takeIf { today in it.start..it.end }
    val proposal = review.suggested
    val trigger = context.dailyPlan().trigger
    val auto = events.filter { it.eventType == BehaviorEventType.AUTO_REDIRECT &&
        it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() in today.minusDays(13)..today }
    val hourly = auto.groupBy { it.timestamp.atZone(ZoneId.systemDefault()).hour / 4 * 4 }
    val identified = hourly.filterValues { group -> group.size >= 4 &&
        group.map { it.timestamp.atZone(ZoneId.systemDefault()).toLocalDate() }.distinct().size >= 3 }
    val highest = identified.values.maxOfOrNull { it.size }
    val peakRedirect = identified.entries.singleOrNull { it.value.size == highest }?.key
    val observed = review.bands.filter { it.exits + it.passes > 0 }.maxByOrNull { it.exits + it.passes }
    val initial = current?.hour ?: proposal?.hour ?: peakRedirect ?: observed?.hour ?: when (trigger) {
        Trigger.WAKE -> 4
        Trigger.NIGHT -> 20
        else -> LocalTime.now().hour / 4 * 4
    }
    var selected by rememberSaveable(today.toString()) { mutableIntStateOf(initial / 4) }
    val band = review.bands[selected]
    var editing by rememberSaveable { mutableStateOf(false) }
    val total = review.bands.sumOf { it.total }
    val peak = review.bands.maxOf { it.total }.coerceAtLeast(1)
    val ink = colors.primary
    val dim = colors.onSurface.copy(.13f)
    val teal = if (colors.surface.luminance() > .5f)
        androidx.compose.ui.graphics.Color(0xFF116859) else androidx.compose.ui.graphics.Color(0xFF82D6BF)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Last 14 days · includes today", color = ink, style = MaterialTheme.typography.labelLarge)
        Text(if (total == 0 && auto.isEmpty()) "Your first week" else "At the block screen",
            fontFamily = FontFamily.Serif, fontSize = 29.sp, lineHeight = 32.sp)
        if (auto.isNotEmpty()) {
            Text(if (auto.size == 1) "1 automatic redirect" else "${auto.size} automatic redirects", color = ink, style = MaterialTheme.typography.titleMedium)
            val most = hourly.values.maxOf { it.size }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                review.bands.forEachIndexed { index, slot ->
                    val count = hourly[slot.hour]?.size ?: 0
                    Column(Modifier.weight(1f).clickable { selected = index }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth(.5f).height(46.dp).background(dim), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(count.toFloat()/most).background(if (selected == index) ink else teal))
                        }
                        Text("%02d".format(slot.hour), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text("${band.label} · Automatic: ${hourly[band.hour]?.size ?: 0}. Redirects are separate from your choices and earn no XP.",
                style = MaterialTheme.typography.bodySmall)
        }
        if (redirectsOnly) {
            Text("Your feeds go back immediately. Pause plans need a challenge. To try one, change the response under Blocked features.")
            TextButton(onClick = openBlocks) { Text("Review response in Protect") }
        }
        fun Int.exits() = if (this == 1) "1 exit" else "$this exits"
        fun Int.passes() = if (this == 1) "1 pass" else "$this passes"
        if (total > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("●  ${review.bands.sumOf { it.exits }.exits()}", color = teal)
                Text("●  ${review.bands.sumOf { it.passes }.passes()}", color = ink)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                review.bands.forEachIndexed { i, slot ->
                    val picked = i == selected
                    val height by animateFloatAsState(slot.total.toFloat() / peak, label = "Choices")
                    Column(Modifier.weight(1f).background(if (picked) ink.copy(.11f) else colors.background,
                        MaterialTheme.shapes.small).clickable { selected = i }
                        .semantics { this.selected = picked; contentDescription = "${slot.label}, ${slot.passes} passes, ${slot.exits} exits" }
                        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.height(86.dp).fillMaxWidth(.44f)) {
                            val h = height * size.height
                            val lower = h * slot.passes / slot.total.coerceAtLeast(1)
                            drawRoundRect(dim, cornerRadius = CornerRadius(6f))
                            drawRect(teal, Offset(0f, size.height - h), Size(size.width, h))
                            drawRect(ink, Offset(0f, size.height - lower), Size(size.width, lower))
                        }
                        Text("%02d".format(slot.hour), color = if (picked) ink else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text("${band.label}  ·  ${band.exits.exits()}  ·  ${band.passes.passes()}",
                style = MaterialTheme.typography.titleMedium)
            Text(when {
                band == proposal -> "You chose to continue on ${band.passDays} separate days in this window. Try a shorter pass here."
                band.total == 0 -> "No decisions recorded in this window."
                else -> "These are recorded choices. Automatic redirects and time spent in apps are excluded."
            })
            if (review.repeatDays >= 2) {
                val count = if (review.repeatPairs == 2) "twice" else "${review.repeatPairs} times"
                Text("You took another pass for the same app within 30 minutes on ${review.repeatDays} days ($count in total).")
            }
            review.mood?.let { mood ->
                Text("You chose “${mood.name.lowercase()}” most often (${review.moodCount} times).",
                    color = colors.onSurfaceVariant)
            }
            if (review.recent.second >= 3 && review.previous.second >= 3) {
                Text("Left without opening · ${review.recent.first}/${review.recent.second} this week, ${review.previous.first}/${review.previous.second} in the prior seven days.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        } else if (auto.isEmpty() && !redirectsOnly) {
            Text("Your first redirect or unlock decision will appear here. Choose one distraction to start.")
            TextButton(onClick = openBlocks) { Text("Choose an app to protect") }
        }
        val trial = saved
        if (trial != null && today >= trial.start && today.minusDays(29) <= trial.start.minusDays(7)) {
            val after = reviewWindow(trial, events)
            Text(if (today <= trial.end) "Your plan so far" else "Your seven-day review",
                style = MaterialTheme.typography.titleMedium)
            Text("${after.exits.exits()} · ${after.passes.passes()} · ${after.automatic} automatic")
            if (today > trial.end) {
                val before = reviewWindow(trial.copy(start = trial.start.minusDays(7)), events)
                Text(when {
                    before.observedDays < 3 || after.observedDays < 3 || before.choices < 4 || after.choices < 4 ->
                        "Too few choices to compare weeks. Try a different time if this window was quiet."
                    after.exits * before.choices > before.exits * after.choices ->
                        "You chose to leave more often than the week before (${before.exits} of ${before.choices}). Keep these hours?"
                    else -> "The week before, you left ${before.exits} of ${before.choices} times. Try another response or a shorter pass."
                })
            }
        }
        if (current != null) {
            HorizontalDivider()
            Text("Through ${current.end.format(DateTimeFormatter.ofPattern("MMM d"))} · ${current.label}",
                color = ink, style = MaterialTheme.typography.titleMedium)
            Text(current.response.action)
            Text(if (current.brief) "One-minute passes during this window." else "Your usual pass length applies.")
            Row {
                TextButton(onClick = { editing = true }) { Text("Edit plan") }
                TextButton(onClick = { context.storePlan(null); saved = null }) { Text("End plan") }
            }
        } else if (!redirectsOnly) {
            Button(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) { Text(if (saved == null) "Try a seven-day plan" else "Plan another week") }
        }
    }
    if (editing) {
        var hour by rememberSaveable { mutableIntStateOf(current?.hour ?: band.hour) }
        var brief by rememberSaveable { mutableStateOf(current?.brief ?: false) }
        var response by rememberSaveable { mutableStateOf(current?.response ?: when (review.mood) {
            JournalMood.STRESSED, JournalMood.BORED -> Replacement.REST
            JournalMood.LONELY -> Replacement.CONNECT
            JournalMood.PROCRASTINATING -> Replacement.TASK
            JournalMood.INTENTIONAL -> Replacement.PURPOSE
            else -> when (trigger) {
                Trigger.NIGHT -> Replacement.NIGHT
                Trigger.WAKE -> Replacement.WAKE
                Trigger.BREAK -> Replacement.REST
                Trigger.STUCK -> Replacement.TASK
                null -> Replacement.HABIT
            }
        }) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("My pause plan") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Choose a daily window for unlock challenges. This won’t add blocks or change strict rules.")
                review.bands.chunked(if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 2 else 3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        group.forEach { slot ->
                            FilterChip(hour == slot.hour, { hour = slot.hour }, { Text(slot.label, fontSize = 12.sp) }, Modifier.weight(1f))
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Limit passes to one minute", Modifier.weight(1f))
                    Switch(brief, { brief = it })
                }
                Replacement.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().clickable { response = option }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(response == option, { response = option })
                        Text(option.title)
                    }
                }
                Text(response.action, color = ink)

            }
        }, confirmButton = {
            Button(onClick = {
                val new = ChoicePlan(current?.start ?: today, hour, response, brief)
                context.storePlan(new)
                saved = new
                selected = hour / 4
                editing = false
            }) { Text(if (current != null) "Save" else "Start 7 days") }
        }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
    }
}
