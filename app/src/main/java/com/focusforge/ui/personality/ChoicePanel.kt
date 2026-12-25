package com.focusforge.ui.personality

import android.content.Context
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
internal fun ChoicePanel(review: ChoiceReview, today: LocalDate, openBlocks: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var saved by remember(today) { mutableStateOf(context.choicePlan()) }
    val current = saved?.takeIf { today in it.start..it.end }
    val proposal = review.suggested
    val initial = current?.hour ?: proposal?.hour ?: LocalTime.now().hour / 4 * 4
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
        Text(if (total == 0) "When do you reach for your phone?" else "At the block screen",
            fontFamily = FontFamily.Serif, fontSize = 29.sp, lineHeight = 32.sp)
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
                Text("You took a second pass for the same app within 30 minutes $count across ${review.repeatDays} days.")
            }
            review.mood?.let { mood ->
                Text("Most common journal label: “${mood.name.lowercase()}” (${review.moodCount} times).",
                    color = colors.onSurfaceVariant)
            }
            if (review.recent.second >= 3 && review.previous.second >= 3) {
                Text("Left without opening · ${review.recent.first}/${review.recent.second} this week, ${review.previous.first}/${review.previous.second} in the prior seven days.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Text("After you choose to leave or continue at a challenge, you’ll see the hours here. Automatic redirects don’t count.")
            TextButton(onClick = openBlocks) { Text("Choose an app to protect") }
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
        } else {
            Button(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) { Text("Try a seven-day plan") }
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
            else -> Replacement.HABIT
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
