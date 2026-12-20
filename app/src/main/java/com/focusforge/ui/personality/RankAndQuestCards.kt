package com.focusforge.ui.personality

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
internal fun RankPanel(progress: RankProgress, today: Int, open: (() -> Unit)? = null) {
    val rank = progress.currentRank
    val metal = listOf(0xFFFFBA83,0xFFD2E5FF,0xFFFFDC76,0xFF7CF0DF,0xFF98C9FF,0xFFFF9985)[rank.group.ordinal]
    val ink = Color(metal)
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { ready = true }
    val fill by animateFloatAsState(if (ready) progress.progressFraction else 0f, tween(750), label="Rank")
    val tilt by animateFloatAsState(if (ready) 0f else -.32f, spring(.67f,210f),label="Medal")
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF162A31), Color(0xFF10161F))))
            .padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(if (open == null) 76.dp else 56.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val r = size.minDimension*.46f
                    drawCircle(ink.copy(.16f),r, style = Stroke(3.dp.toPx()))
                    drawArc(ink,-90f,360f*fill,false,Offset(center.x-r,center.y-r),
                        androidx.compose.ui.geometry.Size(2*r,2*r),style = Stroke(3.dp.toPx(), cap=StrokeCap.Round))
                    val gem = Path()
                    val edges = 6 + rank.group.ordinal
                    for (i in 0 until edges) {
                        val a = 6.283185f*i/edges - 1.5708f + tilt
                        val x = center.x + r*.79f*cos(a)
                        val y = center.y + r*.79f*sin(a)
                        if (i==0) gem.moveTo(x,y) else gem.lineTo(x,y)
                    }
                    gem.close()
                    drawPath(gem,Brush.linearGradient(listOf(ink,ink.copy(.12f),ink.copy(.55f))))
                    drawPath(gem,ink.copy(.82f),style = Stroke(1.dp.toPx()))
                }
                Text(rank.level.toString(),fontWeight=FontWeight.Black,color=Color.White,fontSize=19.sp)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Text("${progress.totalXp} XP   ·   +$today today",color=ink,style=MaterialTheme.typography.labelMedium)
                Text(rank.title,color=Color.White,fontWeight=FontWeight.Bold,fontSize=23.sp)
                Text(progress.nextRank?.let { "${it.minTotalXp-progress.totalXp} XP to ${it.title}" } ?: "All 18 ranks unlocked",
                    color=Color(0xFFD5E3EB),style=MaterialTheme.typography.bodySmall)
            }
            if (open != null) Icon(Icons.Default.ChevronRight,"View progress",tint=ink)
        }
    }
    if (open == null) Surface(shape=RoundedCornerShape(24.dp),content=body)
    else Surface(onClick=open,modifier=Modifier.tactile(),shape=RoundedCornerShape(24.dp),content=body)
}

@Composable
internal fun RankProgressHeroCard(report: PersonalityAnalysisReport) {
    val progress = report.rankProgress
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RankPanel(progress,report.dailyXp.totalXp)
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
            Text("Day-by-Day Progress Memory", fontWeight = FontWeight.Bold)
            Text(
                text = "Stored permanently on-device day by day so your progress carries forward.",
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
