package com.focusforge.ui.personality

import com.focusforge.ui.dailyPlan
import com.focusforge.ui.components.tactile
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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
internal fun RankProgressHeroCard(report: PersonalityAnalysisReport) {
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
        Text(if (left > 0) "$left min left today" else "Daily goal reached", style = MaterialTheme.typography.titleLarge)
        Text("Last 7 days · $days at your ${plan.goal} min goal · $exits " +
            if (exits == 1) "exit" else "exits", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 6 downTo 0) {
                val date = today.date.minusDays(i.toLong())
                val minutes = recent.firstOrNull { it.date == date }?.focusMinutes ?: 0
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally) {
                    val ink = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.size(30.dp)) {
                        val circle = size.copy(width = size.width - 8f, height = size.height - 8f)
                        val pen = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(ink.copy(.16f),0f,360f,false,Offset(4f,4f),circle,style = pen)
                        drawArc(ink,-90f,360f * (minutes.toFloat()/plan.goal.coerceAtLeast(1)).coerceIn(0f,1f),
                            false,Offset(4f,4f),circle,style = pen)
                    }
                    Text(date.dayOfWeek.name.take(2), style = MaterialTheme.typography.labelSmall)
                    Text(if (minutes > 0) "${minutes}m" else "–", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Close breakdown" else "+${report.dailyXp.totalXp} XP today · How it adds up")
        }
        if (expanded) {
            Text("Base · ${report.dailyXp.baseXp} XP    Bonuses · ${report.dailyXp.questXp} XP",
                fontWeight = FontWeight.SemiBold)
            Text("One point per focus minute up to 120, four per 1,000 steps up to 12,000, and ten for your first exit. Rest days never subtract points.")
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
                            text = "${log.date.format(dateFmt)} · ${log.rankTitleAtEnd}",
                            fontWeight = FontWeight.SemiBold
                        )
                        val notePart = log.offlineQuestNote.takeIf { it.isNotBlank() }?.let { " · \"$it\"" }.orEmpty()
                        Text(
                            text = "${log.steps} steps · ${log.focusMinutes}m focus · ${log.resistedCount} resisted$notePart",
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
