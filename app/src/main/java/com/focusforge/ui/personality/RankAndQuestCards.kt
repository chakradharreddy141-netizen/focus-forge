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
private fun Chapter(report: PersonalityAnalysisReport) {
    val rank = report.rankProgress
    val index = rank.currentRank.group.ordinal
    val names = listOf("First light", "Roots", "Grove", "Canopy", "Summit", "Aurora")
    val scenes = com.focusforge.ui.stats.Habitat.entries
    val plan = androidx.compose.ui.platform.LocalContext.current.dailyPlan()
    val today = report.todayProgressLog
    val history = (report.dayHistory + today).associateBy { it.date }.values
    val recent = history.filter { it.date in today.date.minusDays(6)..today.date }
    val days = recent.count { it.focusMinutes >= plan.goal }
    val resisted = recent.sumOf { it.resistedCount }
    val earned = history.count { it.focusMinutes >= 10 }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val drift by animateFloatAsState(if (ready) 1f else 0f, tween(1400), label = "Sunrise")
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
        com.focusforge.ui.stats.Landscape(scenes[index % scenes.size], earned, Modifier.matchParentSize(), drift)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x95070D19), Color.Transparent, Color(0xEB070D19)))))
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("CHAPTER 0${index + 1}   /   06", color = Color.White, letterSpacing = 2.sp, fontSize = 12.sp)
            Text(names[index], color = Color.White, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 34.sp)
            Spacer(Modifier.height(76.dp))
            Text("${rank.currentRank.title}   ·   ${rank.totalXp} XP", color = Color.White, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { if (rank.nextRank == null) 1f else drift * rank.progressFraction },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), color = Color(0xFFFFCA8F), trackColor = Color.White.copy(.24f))
            Text(rank.nextRank?.let { "${it.minTotalXp - rank.totalXp} XP to ${it.title}" } ?: "All 18 ranks reached", color = Color.White)
        }
    }
    Text("Last seven days", style = MaterialTheme.typography.titleLarge)
    Text("Daily goal reached on $days of 7 days")
    val wins = recent.count { it.resistedCount > 0 }
    if (resisted > 0) {
        Text(if (resisted == 1) "You stepped away once this week."
            else "You stepped away $resisted times across $wins " + if (wins == 1) "day." else "days.")
    }
    val left = plan.goal - today.focusMinutes
    Text(if (left > 0) "$left min left on your ${plan.goal} min goal today."
        else "Today’s goal is complete. Rest days keep your XP.", color = MaterialTheme.colorScheme.primary)
    val marks = listOf(1, 3, 7, 14, 30, 60, 100, 180, 365)
    val next = marks.firstOrNull { it > earned }
    val target = next ?: marks.last()
    val fraction by animateFloatAsState(if (ready) (earned.toFloat() / target).coerceAtMost(1f) else 0f,
        tween(800), label = "Milestone")
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    Text(when {
        earned == 0 -> "First pine · Finish 10 minutes in a day."
        next == null -> "$earned days with 10+ minutes"
        else -> "$earned of $next days with 10+ minutes"
    }, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun RankProgressHeroCard(report: PersonalityAnalysisReport) {
    val progress = report.rankProgress
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Chapter(report)
        val recent = (6 downTo 0).map { report.todayProgressLog.date.minusDays(it.toLong()) }
        val minutes = recent.map { date -> report.dayHistory.firstOrNull { it.date == date }?.focusMinutes ?: 0 }
        ForgeCard(onClick={ expanded = !expanded }) {
            Column(Modifier.fillMaxWidth().animateContentSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Rank ${progress.currentRank.level} of 18",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    Text(if (expanded) "Close" else "How XP works",color=MaterialTheme.colorScheme.primary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    recent.forEachIndexed { index, date ->
                        val goal by animateFloatAsState((minutes[index]/25f).coerceIn(0f,1f), tween(500), label="Daily focus")
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val primary = MaterialTheme.colorScheme.primary
                            Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                                drawRoundRect(primary.copy(.13f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
                                if (goal > 0f) drawRoundRect(primary,size=size.copy(width=size.width*goal),
                                    cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
                            }
                            Text(date.dayOfWeek.name.take(2),style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text("${minutes.sum()} min recorded in 7 days · ${minutes.count { it>0 }} focus ${if (minutes.count { it > 0 } == 1) "day" else "days"}",
                    style=MaterialTheme.typography.bodyMedium)
                Text("Today  ·  ${report.dailyXp.baseXp} base XP  +  ${report.dailyXp.questXp} bonus XP",
                    style=MaterialTheme.typography.bodySmall)
                if (expanded) {
                    Text("Each bar fills at 25 minutes. Earn 1 XP per completed focus minute up to 120 a day, 4 per 1,000 steps up to 12,000, and 10 for your first resisted distraction. Daily milestones add bonuses. Rest days cost nothing.",
                        style=MaterialTheme.typography.bodyMedium)
                    RankSystem.RANKS.chunked(3).forEach { group ->
                        val active = group.first().group == progress.currentRank.group
                        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(group.first().title.dropLast(2),fontWeight=FontWeight.Bold,
                                color=if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                group.forEach { rank ->
                                    val reached = progress.totalXp >= rank.minTotalXp
                                    Surface(Modifier.weight(1f),shape=RoundedCornerShape(10.dp),
                                        color=if(reached) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                        Text("${rank.minTotalXp} XP",Modifier.padding(8.dp),style=MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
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
