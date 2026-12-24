package com.focusforge.ui.blocks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.domain.model.*
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

@Composable
fun BlockedSiteCard(
    site: BlockedSite,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onNuclear: () -> Unit,
    onDelete: () -> Unit
) {
    val challengeSummary = if (site.snapBackToSafeUrl && site.pattern.contains("/")) {
        "Auto Snap-Back"
    } else {
        describeChallenge(
            site.unlockChallenge, site.holdDurationSec, site.targetSteps,
            site.mathOperation, site.mathDifficulty
        )
    }
    ShieldSummaryCard(
        title = site.pattern,
        subtitle = "${site.category.name.lowercase().replace('_', ' ')} · $challengeSummary",
        scheduleStart = site.scheduleStart,
        scheduleEnd = site.scheduleEnd,
        isNuclearMode = site.isNuclearMode,
        nuclearExpiresAt = site.nuclearExpiresAt,
        isStrictMode = site.isStrictMode,
        isEnabled = site.isEnabled,
        editDesc = "Edit website rule",
        deleteDesc = "Delete site",
        onToggle = onToggle,
        onEdit = onEdit,
        onNuclear = onNuclear,
        onDelete = onDelete
    )
}

@Composable
fun BlockRuleCard(
    rule: BlockRule,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onNuclear: () -> Unit,
    onDelete: () -> Unit
) {
    val challengeSummary = describeChallenge(
        rule.unlockChallenge, rule.holdDurationSec, rule.targetSteps,
        rule.mathOperation, rule.mathDifficulty
    )
    val subtitle = when (rule.blockType) {
        BlockType.FULL_APP -> "Full app · $challengeSummary"
        BlockType.FEATURE_ONLY -> "Features: ${rule.featureTargets.joinToString { it.name.lowercase() }}"
        BlockType.TIME_BUDGET -> "Daily budget: ${rule.dailyBudgetMinutes ?: 30}m · $challengeSummary"
    }
    ShieldSummaryCard(
        title = rule.appName,
        packageId = rule.packageName,
        subtitle = subtitle,
        scheduleStart = rule.scheduleStart,
        scheduleEnd = rule.scheduleEnd,
        isNuclearMode = rule.isNuclearMode,
        nuclearExpiresAt = rule.nuclearExpiresAt,
        isStrictMode = rule.isStrictMode,
        isEnabled = rule.isEnabled,
        editDesc = "Edit rule",
        deleteDesc = "Delete rule",
        onToggle = onToggle,
        onEdit = onEdit,
        onNuclear = onNuclear,
        onDelete = onDelete
    )
}

@Composable
private fun ShieldSummaryCard(
    packageId: String? = null,
    title: String,
    subtitle: String,
    scheduleStart: LocalTime?,
    scheduleEnd: LocalTime?,
    isNuclearMode: Boolean,
    nuclearExpiresAt: Instant?,
    isStrictMode: Boolean,
    isEnabled: Boolean,
    editDesc: String,
    deleteDesc: String,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onNuclear: () -> Unit,
    onDelete: () -> Unit
) {
    val nuclearRemainingHours = nuclearExpiresAt?.let {
        Duration.between(Instant.now(), it).toHours().coerceAtLeast(0)
    }
    val nuclearActive = isNuclearMode && (nuclearExpiresAt == null || Instant.now().isBefore(nuclearExpiresAt))

    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (packageId != null) {
                AppMark(packageId, title.take(1), MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (scheduleStart != null && scheduleEnd != null) {
                    Text(
                        text = "Schedule: $scheduleStart - $scheduleEnd",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (nuclearActive) {
                    Text(
                        text = "Nuclear Mode active (${nuclearRemainingHours ?: 0}h left)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                } else if (isStrictMode) {
                    Text(
                        text = "Strict Mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Switch(checked = isEnabled, onCheckedChange = { onToggle() }, enabled = !nuclearActive)
            if (!nuclearActive) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Options for $title") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(editDesc) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Nuclear lock") }, onClick = { menu = false; onNuclear() })
                        DropdownMenuItem(text = { Text(deleteDesc, color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}

@Composable
fun NuclearLockDialog(
    targetName: String,
    onDismiss: () -> Unit,
    onActivate: (Int) -> Unit
) {
    var selectedHours by remember { mutableIntStateOf(4) }
    val durations = listOf(1, 4, 8, 12, 24)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activate Nuclear Mode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Locks $targetName completely with NO unlock challenge and NO toggle/delete until time expires.",
                    style = MaterialTheme.typography.bodyMedium
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(durations) { hrs ->
                        FilterChip(
                            selected = selectedHours == hrs,
                            onClick = { selectedHours = hrs },
                            label = { Text("${hrs}h") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onActivate(selectedHours) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Lock ${selectedHours}h")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FeatureChallengeDialog(
    initialChallenge: UnlockChallenge,
    initialHoldSec: Int,
    initialTargetSteps: Int,
    initialMathOp: MathOperation,
    initialMathDiff: ChallengeDifficulty,
    initialCustomSentence: String,
    onDismiss: () -> Unit,
    onSave: (UnlockChallenge, Int, Int, MathOperation, ChallengeDifficulty, String) -> Unit
) {
    var challenge by remember { mutableStateOf(initialChallenge) }
    var holdSec by remember { mutableIntStateOf(initialHoldSec) }
    var targetSteps by remember { mutableIntStateOf(initialTargetSteps) }
    var mathOp by remember { mutableStateOf(initialMathOp) }
    var mathDiff by remember { mutableStateOf(initialMathDiff) }
    var customSentence by remember { mutableStateOf(initialCustomSentence) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Feature Shield Challenge") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    ChallengeCustomizationSection(
                        challenge = challenge,
                        onChallengeChange = { challenge = it },
                        holdDuration = holdSec,
                        onHoldDurationChange = { holdSec = it },
                        targetSteps = targetSteps,
                        onTargetStepsChange = { targetSteps = it },
                        mathOperation = mathOp,
                        onMathOperationChange = { mathOp = it },
                        mathDifficulty = mathDiff,
                        onMathDifficultyChange = { mathDiff = it },
                        customSentence = customSentence,
                        onCustomSentenceChange = { customSentence = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(challenge, holdSec, targetSteps, mathOp, mathDiff, customSentence) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
