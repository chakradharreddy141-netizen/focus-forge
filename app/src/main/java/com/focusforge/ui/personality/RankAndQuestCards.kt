package com.focusforge.ui.personality

import com.focusforge.ui.dailyPlan
import com.focusforge.ui.components.tactile
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import com.focusforge.domain.analytics.RankProgress
import com.focusforge.ui.components.ForgeCard
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.domain.analytics.DailyQuestStatus
import com.focusforge.domain.analytics.DisciplineTierGroup
import com.focusforge.domain.analytics.PersonalityAnalysisReport
import com.focusforge.domain.analytics.RankSystem
import com.focusforge.domain.model.DailyProgressLog
import java.time.format.DateTimeFormatter

@Composable
internal fun RankProgressHeroCard(report: PersonalityAnalysisReport, protectionFirst: Boolean) {
    val plan = androidx.compose.ui.platform.LocalContext.current.dailyPlan()
    val today = report.todayProgressLog
    val recent = report.dayHistory.filter { it.date in today.date.minusDays(6)..today.date }
    val days = recent.count { it.focusMinutes >= plan.goal }
    val exits = recent.sumOf { it.resistedCount }
    val left = plan.goal - today.focusMinutes
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Journey(report.rankProgress)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        val reports = com.focusforge.ui.answers(androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("quick-study", 0))
        val kept = reports.filterValues { it }.keys
        val logged = reports.keys.count { it in today.date.minusDays(6)..today.date }
        val practiced = kept.filter { it in today.date.minusDays(6)..today.date }.toSet() +
            recent.filter { it.resistedCount > 0 || it.focusMinutes >= 10 }.map { it.date }
        val keptWeek = kept.count { it in today.date.minusDays(6)..today.date }
        Text(if (protectionFirst) "Practice on ${practiced.size} of 7 days"
            else if (left > 0) "$left min to your timer goal" else "Timer goal reached",
            style = MaterialTheme.typography.titleLarge)
        val exitsText = if (exits == 1) "1 exit" else "$exits exits"
        val caption = when {
            !protectionFirst -> "Focus goal reached on $days of 7 days"
            logged == 0 && exits == 0 -> "Try your first check-in on Week."
            logged == 0 -> "$exitsText   ·   No check-ins yet"
            logged == 1 -> (if (keptWeek == 1) "One plan kept" else "One day missed") + "   ·   $exitsText"
            else -> "Kept on $keptWeek of $logged logged days   ·   $exitsText"
        }
        Text(caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        WeeklyGrove(today.date, recent, plan.goal, kept)
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Close breakdown" else "+${report.dailyXp.totalXp} XP today · How it adds up")
        }
        if (expanded) {
            Text("Base · ${report.dailyXp.baseXp} XP    Bonuses · ${report.dailyXp.questXp} XP",
                fontWeight = FontWeight.SemiBold)
            Text("A kept plan earns 20 XP, including any 10 XP for choosing to leave. Focus earns 1 XP per minute up to 120. Steps earn 4 XP per 1,000 up to 12,000. Rest days and edits never remove XP.")
            report.dailyXp.quests.filter { it.isCompleted }.forEach {
                Text("${it.title}   +${it.rewardXp} XP", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun QuestsCard(
    quests: List<DailyQuestStatus>,
    offlineNote: String,
    onOpenOfflineQuestDialog: () -> Unit
) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Today’s milestones", fontWeight = FontWeight.Bold)
                    Text(
                        text = "Pick one. The rest can wait.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${quests.count { it.isCompleted }}/${quests.size}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            quests.forEach { quest ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (quest.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (quest.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(quest.title, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (quest.requiresManualClaim && offlineNote.isNotBlank()) "Saved: \"$offlineNote\"" else quest.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "+${quest.rewardXp} XP",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (quest.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = quest.progressLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (quest.requiresManualClaim) {
                    OutlinedButton(
                        onClick = onOpenOfflineQuestDialog,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (offlineNote.isBlank()) "Log time offline (+10 XP)" else "Edit today’s note")
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun DayByDayHistoryCard(history: List<DailyProgressLog>) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d") }
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Daily history", fontWeight = FontWeight.Bold)
            Text(
                text = "Saved on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            history.take(14).forEach { log ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${log.date.format(dateFmt)} · ${RankSystem.RANKS.firstOrNull { it.title == log.rankTitleAtEnd }?.displayTitle ?: log.rankTitleAtEnd}",
                            fontWeight = FontWeight.SemiBold
                        )
                        val notePart = log.offlineQuestNote.takeIf { it.isNotBlank() }?.let { " · \"$it\"" }.orEmpty()
                        Text(
                            text = listOfNotNull(
                                if (RankSystem.QUEST_PLAN in log.completedQuestIds) "Routine credit" else null,
                                log.steps.takeIf { it > 0 }?.let { "$it steps" },
                                log.focusMinutes.takeIf { it > 0 }?.let { "$it min focused" },
                                log.resistedCount.takeIf { it > 0 }?.let { "Chose to leave ×$it" },
                                log.unlockedCount.takeIf { it > 0 }?.let { "Passes ×$it" }
                            ).joinToString(" · ").ifEmpty { "No activity recorded" } + notePart,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "+${log.totalXpEarnedToday} XP",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun OfflineQuestDialog(
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var note by remember(initialNote) { mutableStateOf(initialNote) }
    val ideas = listOf(
        "Read 20 pages offline",
        "Gym / outdoor run",
        "Focused study without phone",
        "Talked / met a friend offline",
        "Cooked or practiced a skill"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Time offline") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "What did you do away from your phone?",
                    style = MaterialTheme.typography.bodySmall
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ideas) { idea ->
                        AssistChip(onClick = { note = idea }, label = { Text(idea, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Your offline win") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(note) }, enabled = note.isNotBlank()) {
                Text(if (initialNote.isBlank()) "Save +10 XP" else "Save changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** The same practice threshold as Week and World. Short sessions still earn XP. */
@Composable
private fun WeeklyGrove(last: java.time.LocalDate, history: List<DailyProgressLog>, goal: Int, kept: Set<java.time.LocalDate>) {
    val dates = (6L downTo 0L).map { last.minusDays(it) }
    var selected by rememberSaveable(last.toString()) { mutableIntStateOf(6) }
    val colors = MaterialTheme.colorScheme
    val pine = if (colors.surface.red > .5f) Color(0xff166457) else Color(0xff86D8BB)
    val gold = colors.primary
    val faint = colors.onSurface.copy(.24f)
    val ticks = listOf(.73f,.68f,.72f,.79f,.76f,.66f,.70f)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.verticalGradient(listOf(pine.copy(.06f),pine.copy(.14f)))).padding(10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            dates.forEachIndexed { index, date ->
                val day = history.find { it.date == date }
                val minutes = day?.focusMinutes ?: 0
                val freedom = (day?.resistedCount ?: 0) > 0 || date in kept
                val ratio = (minutes.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f,1f)
                val height by animateFloatAsState(if (freedom) ratio.coerceAtLeast(.52f) else ratio, spring(.85f, 185f), label = "Growth")
                val chosen = index == selected
                val ink = if (freedom || minutes >= 10) pine else gold
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (chosen) gold.copy(.13f) else Color.Transparent)
                    .clickable { selected = index }
                    .semantics(mergeDescendants = true) {
                        this.selected = chosen
                        contentDescription = "$date, $minutes minutes, ${day?.totalXpEarnedToday ?: 0} XP"
                    }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                        val x = size.width / 2
                        val y = size.height * ticks[index]
                        val left = size.height * ((ticks.getOrElse(index-1) { ticks[index] } + ticks[index]) / 2)
                        val right = size.height * ((ticks.getOrElse(index+1) { ticks[index] } + ticks[index]) / 2)
                        drawLine(faint, Offset(0f,left), Offset(x,y), 1.dp.toPx())
                        drawLine(faint, Offset(x,y), Offset(size.width,right), 1.dp.toPx())
                        if (minutes >= 10 || freedom) {
                            val h = size.height * (.16f + .45f * height)
                            drawLine(ink, Offset(x,y), Offset(x,y-h), 1.4.dp.toPx())
                            repeat(3) { tier ->
                                val r = minOf(size.width * .37f, h * (.18f + tier*.053f))
                                val apex = y - h + h*.2f*tier
                                drawPath(Path().apply {
                                    moveTo(x,apex)
                                    lineTo(x+r,apex+.38f*h)
                                    lineTo(x-r,apex+.38f*h)
                                    close()
                                }, ink.copy(.9f - .1f*tier))
                            }
                        } else drawCircle(faint, 2.dp.toPx(), Offset(x,y))
                        if ((day?.resistedCount ?: 0) > 0) drawCircle(gold, 2.5.dp.toPx(), Offset(x,size.height*.93f))
                    }
                    Text(date.dayOfWeek.name.take(2), style = MaterialTheme.typography.labelSmall,
                        color = if (chosen) gold else colors.onSurfaceVariant)
                }
            }
        }
        val date = dates[selected]
        val day = history.find { it.date == date }
        Text("${date.format(DateTimeFormatter.ofPattern("EEE d"))}  ·  ${day?.focusMinutes ?: 0} min  ·  +${day?.totalXpEarnedToday ?: 0} XP",
            Modifier.padding(top = 9.dp), style = MaterialTheme.typography.titleSmall)
        Text("Trees mark 10+ min of focus, a kept plan or a choice to leave. Gold dots mark exits.", style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant)
    }
}
