package com.focusforge.ui.personality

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
    val progress = report.rankProgress
    val rank = progress.currentRank
    val tierColor = when (rank.group) {
        DisciplineTierGroup.BRONZE -> Color(0xFFCD7F32)
        DisciplineTierGroup.SILVER -> Color(0xFFC0C0C0)
        DisciplineTierGroup.GOLD -> Color(0xFFFFD700)
        DisciplineTierGroup.PLATINUM -> Color(0xFF4DD0E1)
        DisciplineTierGroup.DIAMOND -> Color(0xFF60A5FA)
        DisciplineTierGroup.SPARTAN -> Color(0xFFFF5252)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PATTERN: ${report.archetypeTitle.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = rank.title,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tierColor
                    )
                    Text(
                        text = "Tier ${rank.level} of ${RankSystem.RANKS.size} · ${progress.totalXp} Total XP",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = tierColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "+${report.dailyXp.totalXp} XP",
                            fontWeight = FontWeight.Bold,
                            color = tierColor
                        )
                        Text(
                            text = "today",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = tierColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            val nextLabel = progress.nextRank?.let { next ->
                "${progress.xpIntoCurrentRank}/${progress.xpRequiredForNextRank} XP toward ${next.title}"
            } ?: "Maximum Spartan 3 Rank Reached!"

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(nextLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = "Base +${report.dailyXp.baseXp} · Quests +${report.dailyXp.questXp}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = report.archetypeSummary,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Peak check window: ${report.peakTemptationWindow}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DisciplineTierGroup.entries) { grp ->
                    val unlocked = rank.group.ordinal >= grp.ordinal
                    val active = rank.group == grp
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                text = grp.name.lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (unlocked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    )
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
                Column {
                    Text("Daily Rank-Up Quests", fontWeight = FontWeight.Bold)
                    Text(
                        text = "Finish quests to unlock higher tiers faster",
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
                        tint = if (quest.isCompleted) Color(0xFF4ADE80) else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = if (quest.isCompleted) Color(0xFF4ADE80) else MaterialTheme.colorScheme.primary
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
                        Text(if (offlineNote.isBlank()) "Log Offline Quest (+60 XP)" else "Update Today's Offline Win")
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
        title = { Text("Log Today's Offline Quest") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "FocusForge builds real-world discipline outside the screen. What did you accomplish offline today?",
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
                Text("Claim +60 XP")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
