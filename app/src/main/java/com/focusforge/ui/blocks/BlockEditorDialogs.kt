package com.focusforge.ui.blocks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.R
import com.focusforge.data.detectors.SiteAddress
import com.focusforge.data.detectors.isSiteKeyword
import com.focusforge.domain.engine.ChallengeProblemGenerator
import com.focusforge.domain.model.*
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt

@Composable
private fun SiteRuleTest(pattern: String) {
    var expanded by remember { mutableStateOf(false) }
    // Intentionally not saveable. Example URLs stay out of persistence and history.
    var sample by remember { mutableStateOf("") }
    TextButton(
        onClick = { expanded = !expanded },
        contentPadding = PaddingValues(horizontal = 0.dp)
    ) {
        Text(stringResource(if (expanded) R.string.site_test_hide else R.string.site_test_show))
    }
    AnimatedVisibility(visible = expanded) {
        val matches = remember(pattern, sample) {
            sample.isNotBlank() && ContentDetectors.matchSiteRule(
                sample, listOf(BlockedSite(pattern = pattern)), adultShieldEnabled = false
            ) != null
        }
        OutlinedTextField(
            value = sample,
            onValueChange = { sample = it },
            label = { Text(stringResource(R.string.site_test_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = {
                val message = when {
                    sample.isBlank() -> R.string.site_test_hint
                    matches -> R.string.site_test_match
                    else -> R.string.site_test_no_match
                }
                Text(
                    stringResource(message),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontWeight = if (sample.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (matches) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
}

@Composable
fun SiteRuleEditorDialog(
    existingSite: BlockedSite? = null,
    onDismiss: () -> Unit,
    onSave: (
        String, SiteCategory, UnlockChallenge, Int, Int, MathOperation,
        ChallengeDifficulty, String, LocalTime?, LocalTime?, Set<DayOfWeek>, Boolean, Boolean
    ) -> Unit
) {
    val isEdit = existingSite != null
    var pattern by remember(existingSite?.id) { mutableStateOf(existingSite?.pattern ?: "") }
    val address = remember(pattern) { SiteAddress.parseRule(pattern) }
    val pathOnly = remember(pattern) { SiteAddress.pathOnlyRule(pattern) }
    val valid = isSiteKeyword(pattern) || address != null || pathOnly != null
    val hasPath = !address?.path.isNullOrEmpty()
    var category by remember(existingSite?.id) { mutableStateOf(existingSite?.category ?: SiteCategory.CUSTOM) }
    var challenge by remember(existingSite?.id) { mutableStateOf(existingSite?.unlockChallenge ?: UnlockChallenge.HOLD) }
    var holdDuration by remember(existingSite?.id) { mutableIntStateOf(existingSite?.holdDurationSec ?: 7) }
    var targetSteps by remember(existingSite?.id) { mutableIntStateOf(existingSite?.targetSteps ?: 15) }
    var mathOperation by remember(existingSite?.id) { mutableStateOf(existingSite?.mathOperation ?: MathOperation.ADDITION) }
    var mathDifficulty by remember(existingSite?.id) { mutableStateOf(existingSite?.mathDifficulty ?: ChallengeDifficulty.MEDIUM) }
    var customSentence by remember(existingSite?.id) { mutableStateOf(existingSite?.customSentence ?: "") }
    var useSchedule by remember(existingSite?.id) {
        mutableStateOf(existingSite?.scheduleStart != null && existingSite.scheduleEnd != null)
    }
    var startHour by remember(existingSite?.id) { mutableIntStateOf(existingSite?.scheduleStart?.hour ?: 9) }
    var endHour by remember(existingSite?.id) { mutableIntStateOf(existingSite?.scheduleEnd?.hour ?: 18) }
    var selectedDays by remember(existingSite?.id) {
        mutableStateOf(existingSite?.daysOfWeek?.takeIf { it.isNotEmpty() } ?: DayOfWeek.entries.toSet())
    }
    var isStrictMode by remember(existingSite?.id) { mutableStateOf(existingSite?.isStrictMode ?: false) }
    var snapBackToSafeUrl by remember(existingSite?.id) { mutableStateOf(existingSite?.snapBackToSafeUrl ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isEdit) R.string.site_rule_edit else R.string.site_rule_new)) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text(stringResource(R.string.site_rule_label)) },
                        isError = pattern.isNotBlank() && !valid,
                        supportingText = {
                            Text(when {
                                pattern.isBlank() -> stringResource(R.string.site_rule_hint)
                                !valid -> stringResource(R.string.site_rule_invalid)
                                pathOnly != null -> stringResource(R.string.site_rule_path_only, pathOnly)
                                address == null -> stringResource(R.string.site_rule_keyword)
                                hasPath -> stringResource(R.string.site_rule_path, address.path, address.authority)
                                else -> stringResource(R.string.site_rule_domain, address.authority)
                            })
                        },
                        placeholder = { Text("youtube.com/shorts") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (valid) SiteRuleTest(pattern.trim())
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SiteCategory.entries) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.name.lowercase().replace('_', ' ')) }
                            )
                        }
                    }
                }

                if (hasPath) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = snapBackToSafeUrl, onCheckedChange = { snapBackToSafeUrl = it })
                            Column {
                                Text(stringResource(R.string.site_rule_snap_back), fontWeight = FontWeight.Medium)
                                Text(
                                    text = stringResource(R.string.site_rule_redirect),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    ChallengeCustomizationSection(
                        challenge = challenge, onChallengeChange = { challenge = it },
                        holdDuration = holdDuration, onHoldDurationChange = { holdDuration = it },
                        targetSteps = targetSteps, onTargetStepsChange = { targetSteps = it },
                        mathOperation = mathOperation, onMathOperationChange = { mathOperation = it },
                        mathDifficulty = mathDifficulty, onMathDifficultyChange = { mathDifficulty = it },
                        customSentence = customSentence, onCustomSentenceChange = { customSentence = it }
                    )
                }

                item {
                    ScheduleCustomizationSection(
                        useSchedule = useSchedule, onUseScheduleChange = { useSchedule = it },
                        startHour = startHour, onStartHourChange = { startHour = it },
                        endHour = endHour, onEndHourChange = { endHour = it },
                        selectedDays = selectedDays, onSelectedDaysChange = { selectedDays = it }
                    )
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isStrictMode, onCheckedChange = { isStrictMode = it })
                        Text("Strict Mode (no bypasses allowed)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        pattern, category, challenge, holdDuration, targetSteps,
                        mathOperation, mathDifficulty, customSentence,
                        if (useSchedule) LocalTime.of(startHour, 0) else null,
                        if (useSchedule) LocalTime.of(endHour, 0) else null,
                        selectedDays.ifEmpty { DayOfWeek.entries.toSet() },
                        isStrictMode,
                        snapBackToSafeUrl && hasPath
                    )
                },
                enabled = valid
            ) {
                Text(if (isEdit) "Save Changes" else "Block Website")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BlockRuleEditorDialog(
    installedApps: List<InstalledApp>,
    preselectedApp: InstalledApp? = null,
    existingRule: BlockRule? = null,
    onDismiss: () -> Unit,
    onSave: (
        String, String, BlockType, List<FeatureTarget>, UnlockChallenge,
        Int, Int, MathOperation, ChallengeDifficulty, String,
        Int?, LocalTime?, LocalTime?, Set<DayOfWeek>, Boolean
    ) -> Unit
) {
    val isEdit = existingRule != null
    var selectedApp by remember(existingRule?.id, preselectedApp?.packageName) {
        mutableStateOf(existingRule?.let { InstalledApp(it.packageName, it.appName) } ?: preselectedApp)
    }
    var blockType by remember(existingRule?.id) { mutableStateOf(existingRule?.blockType ?: BlockType.FULL_APP) }
    var challenge by remember(existingRule?.id) { mutableStateOf(existingRule?.unlockChallenge ?: UnlockChallenge.HOLD) }
    var holdDuration by remember(existingRule?.id) { mutableIntStateOf(existingRule?.holdDurationSec ?: 7) }
    var targetSteps by remember(existingRule?.id) { mutableIntStateOf(existingRule?.targetSteps ?: 15) }
    var mathOperation by remember(existingRule?.id) { mutableStateOf(existingRule?.mathOperation ?: MathOperation.ADDITION) }
    var mathDifficulty by remember(existingRule?.id) { mutableStateOf(existingRule?.mathDifficulty ?: ChallengeDifficulty.MEDIUM) }
    var customSentence by remember(existingRule?.id) { mutableStateOf(existingRule?.customSentence ?: "") }
    var budgetMinutes by remember(existingRule?.id) { mutableIntStateOf(existingRule?.dailyBudgetMinutes ?: 30) }
    var selectedFeatures by remember(existingRule?.id) {
        mutableStateOf(
            existingRule?.featureTargets?.takeIf { it.isNotEmpty() }?.toSet()
                ?: setOf(FeatureTarget.REELS, FeatureTarget.SHORTS)
        )
    }
    var useSchedule by remember(existingRule?.id) {
        mutableStateOf(existingRule?.scheduleStart != null && existingRule.scheduleEnd != null)
    }
    var startHour by remember(existingRule?.id) { mutableIntStateOf(existingRule?.scheduleStart?.hour ?: 9) }
    var endHour by remember(existingRule?.id) { mutableIntStateOf(existingRule?.scheduleEnd?.hour ?: 18) }
    var selectedDays by remember(existingRule?.id) {
        mutableStateOf(existingRule?.daysOfWeek?.takeIf { it.isNotEmpty() } ?: DayOfWeek.entries.toSet())
    }
    var isStrictMode by remember(existingRule?.id) { mutableStateOf(existingRule?.isStrictMode ?: false) }
    var searchQuery by remember(existingRule?.id, preselectedApp?.packageName) {
        mutableStateOf(preselectedApp?.appName ?: "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit ${existingRule!!.appName}" else "Add an app rule") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isEdit) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search installed apps") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                        )
                    }

                    val filtered = installedApps.filter {
                        searchQuery.isBlank() ||
                            it.appName.contains(searchQuery, ignoreCase = true) ||
                            it.packageName.contains(searchQuery, ignoreCase = true)
                    }
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedApp = app },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedApp?.packageName == app.packageName, onClick = { selectedApp = app })
                            AppMark(app.packageName, app.appName.take(1), MaterialTheme.colorScheme.secondary)
                            Text(text = app.appName, modifier = Modifier.weight(1f).padding(start = 10.dp))
                        }
                    }
                }

                item {
                    Text("Block Mode", fontWeight = FontWeight.SemiBold)
                    BlockType.entries.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { blockType = type },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = blockType == type, onClick = { blockType = type })
                            Text(
                                when (type) {
                                    BlockType.FULL_APP -> "Entire app"
                                    BlockType.FEATURE_ONLY -> "Specific features (Reels, Shorts...)"
                                    BlockType.TIME_BUDGET -> "Daily time budget"
                                }
                            )
                        }
                    }
                }

                if (blockType == BlockType.FEATURE_ONLY) {
                    item {
                        Text("Target Features", fontWeight = FontWeight.SemiBold)
                        FeatureTarget.entries.forEach { feature ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = feature in selectedFeatures,
                                    onCheckedChange = {
                                        selectedFeatures = if (it) selectedFeatures + feature else selectedFeatures - feature
                                    }
                                )
                                Text(feature.name.lowercase().replaceFirstChar { it.uppercase() })
                            }
                        }
                    }
                }

                if (blockType == BlockType.TIME_BUDGET) {
                    item {
                        Text("Daily budget: ${budgetMinutes} min/day", fontWeight = FontWeight.Medium)
                        Slider(
                            value = budgetMinutes.toFloat(),
                            onValueChange = { budgetMinutes = it.roundToInt() },
                            valueRange = 5f..180f,
                            steps = 34
                        )
                    }
                }

                item {
                    ChallengeCustomizationSection(
                        challenge = challenge, onChallengeChange = { challenge = it },
                        holdDuration = holdDuration, onHoldDurationChange = { holdDuration = it },
                        targetSteps = targetSteps, onTargetStepsChange = { targetSteps = it },
                        mathOperation = mathOperation, onMathOperationChange = { mathOperation = it },
                        mathDifficulty = mathDifficulty, onMathDifficultyChange = { mathDifficulty = it },
                        customSentence = customSentence, onCustomSentenceChange = { customSentence = it }
                    )
                }

                item {
                    ScheduleCustomizationSection(
                        useSchedule = useSchedule, onUseScheduleChange = { useSchedule = it },
                        startHour = startHour, onStartHourChange = { startHour = it },
                        endHour = endHour, onEndHourChange = { endHour = it },
                        selectedDays = selectedDays, onSelectedDaysChange = { selectedDays = it }
                    )
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isStrictMode, onCheckedChange = { isStrictMode = it })
                        Text("Strict Mode (no bypasses allowed)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedApp?.let { app ->
                        onSave(
                            app.packageName, app.appName, blockType,
                            if (blockType == BlockType.FEATURE_ONLY) selectedFeatures.toList() else emptyList(),
                            challenge, holdDuration, targetSteps, mathOperation, mathDifficulty, customSentence,
                            if (blockType == BlockType.TIME_BUDGET) budgetMinutes else null,
                            if (useSchedule) LocalTime.of(startHour, 0) else null,
                            if (useSchedule) LocalTime.of(endHour, 0) else null,
                            selectedDays.ifEmpty { DayOfWeek.entries.toSet() },
                            isStrictMode
                        )
                    }
                },
                enabled = selectedApp != null
            ) {
                Text(if (isEdit) "Save Changes" else "Add Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun ScheduleCustomizationSection(
    useSchedule: Boolean,
    onUseScheduleChange: (Boolean) -> Unit,
    startHour: Int,
    onStartHourChange: (Int) -> Unit,
    endHour: Int,
    onEndHourChange: (Int) -> Unit,
    selectedDays: Set<DayOfWeek>,
    onSelectedDaysChange: (Set<DayOfWeek>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = useSchedule, onCheckedChange = onUseScheduleChange)
            Text("Schedule specific hours", fontWeight = FontWeight.SemiBold)
        }
        if (useSchedule) {
            Text("Active from ${"%02d:00".format(startHour)} to ${"%02d:00".format(endHour)}")
            Slider(
                value = startHour.toFloat(),
                onValueChange = { onStartHourChange(it.roundToInt()) },
                valueRange = 0f..23f,
                steps = 22
            )
            Slider(
                value = endHour.toFloat(),
                onValueChange = { onEndHourChange(it.roundToInt()) },
                valueRange = 0f..23f,
                steps = 22
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(DayOfWeek.entries) { day ->
                    FilterChip(
                        selected = day in selectedDays,
                        onClick = {
                            onSelectedDaysChange(if (day in selectedDays) selectedDays - day else selectedDays + day)
                        },
                        label = { Text(day.getDisplayName(TextStyle.NARROW, LocalConfiguration.current.locales[0])) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ChallengeCustomizationSection(
    challenge: UnlockChallenge,
    onChallengeChange: (UnlockChallenge) -> Unit,
    holdDuration: Int,
    onHoldDurationChange: (Int) -> Unit,
    targetSteps: Int,
    onTargetStepsChange: (Int) -> Unit,
    mathOperation: MathOperation,
    onMathOperationChange: (MathOperation) -> Unit,
    mathDifficulty: ChallengeDifficulty,
    onMathDifficultyChange: (ChallengeDifficulty) -> Unit,
    customSentence: String,
    onCustomSentenceChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Unlock Challenge", fontWeight = FontWeight.SemiBold)
        UnlockChallenge.entries.forEach { ch ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onChallengeChange(ch) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = challenge == ch, onClick = { onChallengeChange(ch) })
                Text(
                    when (ch) {
                        UnlockChallenge.HOLD -> "Hold button (${holdDuration}s)"
                        UnlockChallenge.MATH -> "Solve math problem"
                        UnlockChallenge.TYPE_SENTENCE -> "Type commitment sentence"
                        UnlockChallenge.STEPS -> "Walk $targetSteps steps"
                        UnlockChallenge.NONE -> "No unlock (hard block)"
                    }
                )
            }
        }

        when (challenge) {
            UnlockChallenge.HOLD -> {
                Text("Hold duration: ${holdDuration}s", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = holdDuration.toFloat(),
                    onValueChange = { onHoldDurationChange(it.roundToInt()) },
                    valueRange = 3f..120f
                )
            }
            UnlockChallenge.MATH -> {
                Text("Math Operation", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MathOperation.entries) { op ->
                        FilterChip(
                            selected = mathOperation == op,
                            onClick = { onMathOperationChange(op) },
                            label = {
                                Text(
                                    when (op) {
                                        MathOperation.ADDITION -> "Add (+)"
                                        MathOperation.SUBTRACTION -> "Subtract (-)"
                                        MathOperation.MULTIPLICATION -> "Multiply (x)"
                                        MathOperation.MIXED -> "Mixed"
                                    }
                                )
                            }
                        )
                    }
                }
                Text("Difficulty", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChallengeDifficulty.entries.forEach { diff ->
                        FilterChip(
                            selected = mathDifficulty == diff,
                            onClick = { onMathDifficultyChange(diff) },
                            label = { Text(diff.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    text = "Sample: ${ChallengeProblemGenerator.previewExample(mathOperation, mathDifficulty)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            UnlockChallenge.STEPS -> {
                Text("Step Target Meter: $targetSteps steps", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = targetSteps.toFloat(),
                    onValueChange = { onTargetStepsChange((it / 5f).roundToInt() * 5) },
                    valueRange = 5f..100f,
                    steps = 18
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(10, 15, 25, 40, 60, 100)) { preset ->
                        FilterChip(
                            selected = targetSteps == preset,
                            onClick = { onTargetStepsChange(preset) },
                            label = { Text("$preset") }
                        )
                    }
                }
            }
            UnlockChallenge.TYPE_SENTENCE -> {
                OutlinedTextField(
                    value = customSentence,
                    onValueChange = onCustomSentenceChange,
                    label = { Text("Custom commitment phrase (optional)") },
                    placeholder = { Text("Leave blank for built-in quotes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            UnlockChallenge.NONE -> Unit
        }
    }
}
