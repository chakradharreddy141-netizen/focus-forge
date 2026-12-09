package com.focusforge.ui.blocks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.engine.ChallengeProblemGenerator
import com.focusforge.domain.model.*
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val PlatformPackages = setOf(
    "com.instagram.android",
    "com.google.android.youtube",
    "com.snapchat.android",
    "com.facebook.katana",
    "com.twitter.android",
    "com.reddit.frontpage"
)

@Composable
fun BlocksScreen(viewModel: BlocksViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) viewModel.showAddRuleDialog()
                    else viewModel.showAddSiteDialog()
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add block")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Shields",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Toggle individual distractions or whole apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Apps & Features") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Websites (${state.sites.size})") }
                )
            }

            state.statusBanner?.let { msg ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { viewModel.clearBanner() }) { Text("OK") }
                    }
                }
            }

            if (selectedTab == 0) {
                WallHabitStyleAppsTab(state = state, viewModel = viewModel)
            } else {
                WebsitesTabContent(state = state, viewModel = viewModel)
            }
        }

        if (state.showAddRuleDialog || state.editingRule != null) {
            BlockRuleEditorDialog(
                installedApps = state.installedApps,
                preselectedApp = state.preselectedApp,
                existingRule = state.editingRule,
                onDismiss = {
                    viewModel.hideAddRuleDialog()
                    viewModel.closeEditRuleDialog()
                },
                onSave = { pkg, name, type, features, challenge, duration, steps, mathOp, mathDiff, sentence, budget, start, end, days, strict ->
                    val existing = state.editingRule
                    if (existing != null) {
                        viewModel.updateRule(
                            existing, type, features, challenge, duration,
                            steps, mathOp, mathDiff, sentence,
                            budget, start, end, days, strict
                        )
                    } else {
                        viewModel.addRule(
                            pkg, name, type, features, challenge, duration,
                            steps, mathOp, mathDiff, sentence,
                            budget, start, end, days, strict
                        )
                    }
                }
            )
        }

        if (state.showFeatureChallengeDialog) {
            FeatureChallengeDialog(
                initialChallenge = state.featureChallengeType,
                initialHoldSec = state.featureHoldSec,
                initialTargetSteps = state.featureTargetSteps,
                initialMathOp = state.featureMathOp,
                initialMathDiff = state.featureMathDiff,
                initialCustomSentence = state.featureCustomSentence,
                onDismiss = { viewModel.hideFeatureChallengeDialog() },
                onSave = { ch, hold, steps, op, diff, sentence ->
                    viewModel.saveFeatureChallengeConfig(ch, hold, steps, op, diff, sentence)
                }
            )
        }

        if (state.showAddSiteDialog) {
            AddSiteDialog(
                onDismiss = { viewModel.hideAddSiteDialog() },
                onAdd = { pattern, cat -> viewModel.addBlockedSite(pattern, cat) }
            )
        }

        state.nuclearTargetRule?.let { rule ->
            NuclearLockDialog(
                rule = rule,
                onDismiss = { viewModel.closeNuclearDialog() },
                onActivate = { hours -> viewModel.activateNuclearMode(rule, hours) }
            )
        }
    }
}

@Composable
private fun WallHabitStyleAppsTab(state: BlocksUiState, viewModel: BlocksViewModel) {
    val featureRulesByPkg = remember(state.rules) {
        state.rules.filter { it.blockType == BlockType.FEATURE_ONLY && it.isEnabled }
            .groupBy { it.packageName }
            .mapValues { (_, list) -> list.flatMap { it.featureTargets }.toSet() }
    }
    val fullEnabledPkgs = remember(state.rules) {
        state.rules.filter { it.blockType == BlockType.FULL_APP && it.isEnabled }
            .map { it.packageName }
            .toSet()
    }
    // Show ALL whole-app and time-budget rules (including YouTube, Instagram, X, Facebook, Snapchat, Reddit)
    // plus any non-platform feature rules so nothing created via + Add App is ever hidden!
    val customAppRules = remember(state.rules) {
        state.rules.filter {
            it.blockType != BlockType.FEATURE_ONLY || it.packageName !in PlatformPackages
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // WallHabit-style Action Mode Switcher (Snap Back vs Customizable Friction Challenge)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("When a blocked feature is opened", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.instantFeatureBlock,
                            onClick = { viewModel.setInstantFeatureBlock(true) },
                            leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Snap Back (Instant)") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !state.instantFeatureBlock,
                            onClick = { viewModel.setInstantFeatureBlock(false) },
                            leadingIcon = { Icon(Icons.Default.PanTool, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Challenge") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AnimatedVisibility(visible = !state.instantFeatureBlock) {
                        Column {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.showFeatureChallengeDialog() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                val summary = describeChallenge(
                                    state.featureChallengeType,
                                    state.featureHoldSec,
                                    state.featureTargetSteps,
                                    state.featureMathOp,
                                    state.featureMathDiff
                                )
                                Text("Feature Challenge: $summary")
                            }
                        }
                    }
                }
            }
        }

        // 1. Instagram Card
        item {
            val pkg = "com.instagram.android"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()
            val activeCount = targets.size + (if (state.instagramDmsOnly) 1 else 0) + (if (isFull) 1 else 0)

            PlatformShieldCard(
                title = "Instagram",
                badgeText = "IG",
                badgeColor = Color(0xFFE1306C),
                activeCount = activeCount,
                initiallyExpanded = true
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.Movie,
                    title = "Block Reels",
                    subtitle = "Blocks Reels tab & full-screen Reels player",
                    checked = FeatureTarget.REELS in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.REELS, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Explore,
                    title = "Block Explore Page",
                    subtitle = "Blocks Search & Explore discovery grid",
                    checked = FeatureTarget.EXPLORE in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.EXPLORE, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.AutoStories,
                    title = "Block Stories",
                    subtitle = "Blocks full-screen Story & Highlight viewer",
                    checked = FeatureTarget.STORIES in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.STORIES, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.DynamicFeed,
                    title = "Block Home Feed",
                    subtitle = "Blocks endless Home feed scrolling",
                    checked = FeatureTarget.FEED in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.FEED, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.ChatBubbleOutline,
                    title = "DMs-Only Mode",
                    subtitle = "Jumps straight to DMs & blocks Reels/Explore/Stories",
                    checked = state.instagramDmsOnly,
                    enabled = !isFull,
                    onCheckedChange = { viewModel.setInstagramDmsOnly(it) }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire Instagram App",
                    subtitle = "Locks whole app (customize challenge below in App Walls)",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "Instagram", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "Instagram") })
            }
        }

        // 2. YouTube Card
        item {
            val pkg = "com.google.android.youtube"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()
            val activeCount = targets.size +
                (if (state.youtubeStudyMode) 1 else 0) +
                (if (state.youtubeAutoSkipAds) 1 else 0) +
                (if (isFull) 1 else 0)

            var whitelistDraft by remember(state.youtubeWhitelistKeywords) {
                mutableStateOf(state.youtubeWhitelistKeywords)
            }

            PlatformShieldCard(
                title = "YouTube",
                badgeText = "YT",
                badgeColor = Color(0xFFFF0000),
                activeCount = activeCount,
                initiallyExpanded = true
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.SlowMotionVideo,
                    title = "Block Shorts",
                    subtitle = "Blocks Shorts tab & player, keeps normal videos working",
                    checked = FeatureTarget.SHORTS in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.SHORTS, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.FastForward,
                    title = "Auto-Skip YouTube Ads",
                    subtitle = "Uses Accessibility to tap 'Skip' automatically when skippable ads become ready",
                    checked = state.youtubeAutoSkipAds,
                    enabled = !isFull,
                    onCheckedChange = { viewModel.setYoutubeAutoSkipAds(it) }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Explore,
                    title = "Block Explore / Trending",
                    subtitle = "Blocks YouTube Explore discovery tab",
                    checked = FeatureTarget.EXPLORE in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.EXPLORE, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Comment,
                    title = "Block Comments",
                    subtitle = "Closes YouTube comment drawer automatically",
                    checked = FeatureTarget.COMMENTS in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.COMMENTS, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.School,
                    title = "YouTube Study Mode",
                    subtitle = "Blocks Shorts/Explore & non-study videos using whitelist",
                    checked = state.youtubeStudyMode,
                    enabled = !isFull,
                    onCheckedChange = { viewModel.setYoutubeStudyMode(it) }
                )
                if (state.youtubeStudyMode) {
                    OutlinedTextField(
                        value = whitelistDraft,
                        onValueChange = { whitelistDraft = it },
                        label = { Text("Study keywords (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        trailingIcon = {
                            IconButton(onClick = { viewModel.setYoutubeWhitelist(whitelistDraft) }) {
                                Icon(Icons.Default.Save, contentDescription = "Save whitelist")
                            }
                        }
                    )
                }
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire YouTube App",
                    subtitle = "Locks whole app (customize challenge below in App Walls)",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "YouTube", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "YouTube") })
            }
        }

        // 3. Snapchat Card
        item {
            val pkg = "com.snapchat.android"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()

            PlatformShieldCard(
                title = "Snapchat",
                badgeText = "SC",
                badgeColor = Color(0xFFE6C600),
                activeCount = targets.size + (if (isFull) 1 else 0),
                initiallyExpanded = false
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.PlayCircle,
                    title = "Block Spotlight & Discover",
                    subtitle = "Keeps Snaps & Chat working",
                    checked = FeatureTarget.FEED in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Snapchat", FeatureTarget.FEED, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire Snapchat App",
                    subtitle = "Full app lock",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "Snapchat", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "Snapchat") })
            }
        }

        // 4. Facebook Card
        item {
            val pkg = "com.facebook.katana"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()

            PlatformShieldCard(
                title = "Facebook",
                badgeText = "FB",
                badgeColor = Color(0xFF1877F2),
                activeCount = targets.size + (if (isFull) 1 else 0),
                initiallyExpanded = false
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.Movie,
                    title = "Block Facebook Reels",
                    subtitle = "Blocks short-form video loops",
                    checked = FeatureTarget.REELS in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.REELS, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.AutoStories,
                    title = "Block Facebook Stories",
                    subtitle = "Blocks full-screen Story viewer",
                    checked = FeatureTarget.STORIES in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.STORIES, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.DynamicFeed,
                    title = "Block News Feed",
                    subtitle = "Blocks infinite scroll timeline",
                    checked = FeatureTarget.FEED in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.FEED, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire Facebook App",
                    subtitle = "Full app lock",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "Facebook", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "Facebook") })
            }
        }

        // 5. X (Twitter) Card
        item {
            val pkg = "com.twitter.android"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()

            PlatformShieldCard(
                title = "X (Twitter)",
                badgeText = "X",
                badgeColor = Color(0xFF475569),
                activeCount = targets.size + (if (isFull) 1 else 0),
                initiallyExpanded = false
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.DynamicFeed,
                    title = "Block For You Feed",
                    subtitle = "Blocks algorithmic For You tab",
                    checked = FeatureTarget.FEED in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "X", FeatureTarget.FEED, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Explore,
                    title = "Block Trending & Explore",
                    subtitle = "Blocks Search/Trending feeds",
                    checked = FeatureTarget.EXPLORE in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "X", FeatureTarget.EXPLORE, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire X App",
                    subtitle = "Full app lock",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "X", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "X") })
            }
        }

        // 6. Reddit Card
        item {
            val pkg = "com.reddit.frontpage"
            val isFull = pkg in fullEnabledPkgs
            val targets = featureRulesByPkg[pkg] ?: emptySet()

            PlatformShieldCard(
                title = "Reddit",
                badgeText = "R",
                badgeColor = Color(0xFFFF4500),
                activeCount = targets.size + (if (isFull) 1 else 0),
                initiallyExpanded = false
            ) {
                FeatureToggleRow(
                    icon = Icons.Default.Whatshot,
                    title = "Block Popular & Watch",
                    subtitle = "Blocks Popular/Watch feeds",
                    checked = FeatureTarget.FEED in targets,
                    enabled = !isFull,
                    onCheckedChange = {
                        viewModel.togglePlatformFeature(pkg, "Reddit", FeatureTarget.FEED, it)
                    }
                )
                HorizontalDivider()
                FeatureToggleRow(
                    icon = Icons.Default.Lock,
                    title = "Block Entire Reddit App",
                    subtitle = "Full app lock",
                    checked = isFull,
                    isDanger = true,
                    onCheckedChange = {
                        viewModel.togglePlatformFullBlock(pkg, "Reddit", it)
                    }
                )
                PlatformCustomWallLink(onClick = { viewModel.openCustomWallForPlatform(pkg, "Reddit") })
            }
        }

        // 7. All App Walls & Budgets (includes YouTube, Instagram, X, etc.!)
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "App Walls & Budgets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { viewModel.showAddRuleDialog() }) {
                    Text("+ Add App")
                }
            }
        }

        if (customAppRules.isEmpty()) {
            item {
                Text(
                    text = "Tap + to add a Math, Steps, Hold wall, daily minute budget, schedule, or Nuclear lock for any app (including YouTube, Instagram, X).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(customAppRules, key = { it.id }) { rule ->
                BlockRuleCard(
                    rule = rule,
                    onToggle = { viewModel.toggleRule(rule) },
                    onEdit = { viewModel.openEditRuleDialog(rule) },
                    onNuclear = { viewModel.openNuclearDialog(rule) },
                    onDelete = { viewModel.deleteRule(rule) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun PlatformCustomWallLink(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onClick) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Custom Challenge / Time Budget")
        }
    }
}

@Composable
private fun PlatformShieldCard(
    title: String,
    badgeText: String,
    badgeColor: Color,
    activeCount: Int,
    initiallyExpanded: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Card {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (activeCount == 0) "Tap to choose features to block"
                        else "$activeCount shield${if (activeCount > 1) "s" else ""} active",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun FeatureToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                isDanger && checked -> MaterialTheme.colorScheme.error
                checked -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (enabled) 1f else 0.45f
                )
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun WebsitesTabContent(state: BlocksUiState, viewModel: BlocksViewModel) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Adult & NSFW Shield", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Offline keyword & domain protection across Chrome, Brave, Edge, Firefox, Opera & Samsung Internet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.adultSiteShield,
                        onCheckedChange = { viewModel.setAdultSiteShield(it) }
                    )
                }
            }
        }

        item {
            Text("Quick Presets", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(
                        onClick = { viewModel.addSitePreset(SiteCategory.SOCIAL) },
                        label = { Text("+ Social Web") }
                    )
                }
                item {
                    AssistChip(
                        onClick = { viewModel.addSitePreset(SiteCategory.NEWS_GAMING) },
                        label = { Text("+ Entertainment") }
                    )
                }
                item {
                    AssistChip(
                        onClick = { viewModel.addSitePreset(SiteCategory.ADULT) },
                        label = { Text("+ Adult Top Sites") }
                    )
                }
            }
        }

        items(state.sites, key = { it.id }) { site ->
            Card {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(site.pattern, fontWeight = FontWeight.Medium)
                        Text(
                            site.category.name.lowercase().replace('_', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = site.isEnabled,
                        onCheckedChange = { viewModel.toggleSite(site) }
                    )
                    IconButton(onClick = { viewModel.deleteSite(site) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete site",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BlockRuleCard(
    rule: BlockRule,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onNuclear: () -> Unit,
    onDelete: () -> Unit
) {
    val nuclearRemainingHours = rule.nuclearExpiresAt?.let {
        Duration.between(Instant.now(), it).toHours().coerceAtLeast(0)
    }
    val nuclearActive = rule.isNuclearMode &&
        (rule.nuclearExpiresAt == null || Instant.now().isBefore(rule.nuclearExpiresAt))

    val challengeSummary = describeChallenge(
        rule.unlockChallenge,
        rule.holdDurationSec,
        rule.targetSteps,
        rule.mathOperation,
        rule.mathDifficulty
    )

    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = rule.appName, fontWeight = FontWeight.SemiBold)
                Text(
                    text = when (rule.blockType) {
                        BlockType.FULL_APP -> "Full app · $challengeSummary"
                        BlockType.FEATURE_ONLY -> "Features: ${rule.featureTargets.joinToString { it.name.lowercase() }}"
                        BlockType.TIME_BUDGET -> "Daily budget: ${rule.dailyBudgetMinutes ?: 30}m · $challengeSummary"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (rule.scheduleStart != null && rule.scheduleEnd != null) {
                    Text(
                        text = "Schedule: ${rule.scheduleStart} - ${rule.scheduleEnd}",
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
                } else if (rule.isStrictMode) {
                    Text(
                        text = "Strict Mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!nuclearActive) {
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit rule",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onNuclear, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Whatshot,
                        contentDescription = "Nuclear lock",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Switch(
                checked = rule.isEnabled,
                onCheckedChange = { onToggle() }
            )

            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete rule",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun NuclearLockDialog(
    rule: BlockRule,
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
                    "Locks ${rule.appName} completely with NO unlock challenge and NO toggle/delete until time expires.",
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
fun AddSiteDialog(
    onDismiss: () -> Unit,
    onAdd: (String, SiteCategory) -> Unit
) {
    var pattern by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SiteCategory.CUSTOM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Block Website or Keyword") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Domain or keyword") },
                    placeholder = { Text("e.g. reddit.com, shorts, twitch.tv") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
        },
        confirmButton = {
            Button(
                onClick = { onAdd(pattern, category) },
                enabled = pattern.isNotBlank()
            ) { Text("Block") }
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
        mutableStateOf(
            existingRule?.let { InstalledApp(it.packageName, it.appName) } ?: preselectedApp
        )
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
        title = {
            Text(if (isEdit) "Edit ${existingRule!!.appName}" else "Add App Wall / Budget")
        },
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
                            label = { Text("Search any installed app (YouTube, IG, X...)") },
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
                            RadioButton(
                                selected = selectedApp?.packageName == app.packageName,
                                onClick = { selectedApp = app }
                            )
                            Text(text = app.appName, modifier = Modifier.weight(1f))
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
                                        selectedFeatures = if (it) selectedFeatures + feature
                                        else selectedFeatures - feature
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
                        challenge = challenge,
                        onChallengeChange = { challenge = it },
                        holdDuration = holdDuration,
                        onHoldDurationChange = { holdDuration = it },
                        targetSteps = targetSteps,
                        onTargetStepsChange = { targetSteps = it },
                        mathOperation = mathOperation,
                        onMathOperationChange = { mathOperation = it },
                        mathDifficulty = mathDifficulty,
                        onMathDifficultyChange = { mathDifficulty = it },
                        customSentence = customSentence,
                        onCustomSentenceChange = { customSentence = it }
                    )
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useSchedule, onCheckedChange = { useSchedule = it })
                        Text("Schedule specific hours", fontWeight = FontWeight.SemiBold)
                    }
                }

                if (useSchedule) {
                    item {
                        Text("Active from ${"%02d:00".format(startHour)} to ${"%02d:00".format(endHour)}")
                        Slider(
                            value = startHour.toFloat(),
                            onValueChange = { startHour = it.roundToInt() },
                            valueRange = 0f..23f,
                            steps = 22
                        )
                        Slider(
                            value = endHour.toFloat(),
                            onValueChange = { endHour = it.roundToInt() },
                            valueRange = 0f..23f,
                            steps = 22
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(DayOfWeek.entries) { day ->
                                FilterChip(
                                    selected = day in selectedDays,
                                    onClick = {
                                        selectedDays = if (day in selectedDays) selectedDays - day
                                        else selectedDays + day
                                    },
                                    label = { Text(day.getDisplayName(TextStyle.NARROW, Locale.getDefault())) }
                                )
                            }
                        }
                    }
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
                            app.packageName,
                            app.appName,
                            blockType,
                            if (blockType == BlockType.FEATURE_ONLY) selectedFeatures.toList() else emptyList(),
                            challenge,
                            holdDuration,
                            targetSteps,
                            mathOperation,
                            mathDifficulty,
                            customSentence,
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
private fun ChallengeCustomizationSection(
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

private fun describeChallenge(
    challenge: UnlockChallenge,
    holdSec: Int,
    targetSteps: Int,
    mathOp: MathOperation,
    mathDiff: ChallengeDifficulty
): String = when (challenge) {
    UnlockChallenge.HOLD -> "Hold ${holdSec}s"
    UnlockChallenge.STEPS -> "Walk $targetSteps steps"
    UnlockChallenge.TYPE_SENTENCE -> "Type prompt"
    UnlockChallenge.NONE -> "No unlock"
    UnlockChallenge.MATH -> {
        val op = when (mathOp) {
            MathOperation.ADDITION -> "+"
            MathOperation.SUBTRACTION -> "-"
            MathOperation.MULTIPLICATION -> "x"
            MathOperation.MIXED -> "Mixed"
        }
        val diff = mathDiff.name.lowercase().replaceFirstChar { it.uppercase() }
        "Math ($op · $diff)"
    }
}
