package com.focusforge.ui.blocks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.domain.model.BlockType
import com.focusforge.domain.model.FeatureTarget

@Composable
internal fun WallHabitStyleAppsTab(state: BlocksUiState, viewModel: BlocksViewModel, request: Long?, consumed: () -> Unit) {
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
    val customAppRules = remember(state.rules) {
        state.rules.filter {
            it.blockType != BlockType.FEATURE_ONLY || it.packageName !in PlatformPackages
        }
    }

    var showResponse by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { ProtectionPanel(state, viewModel, request, consumed) }
        if (featureRulesByPkg.isNotEmpty() || state.instagramDmsOnly || state.youtubeStudyMode) item {
            TextButton(onClick = { showResponse = !showResponse }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("When a feed opens", color = MaterialTheme.colorScheme.onSurface)
                    Text(if (state.instantFeatureBlock) "Return immediately" else "Pause before a pass",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(if (showResponse) "Close" else "Change")
            }
            AnimatedVisibility(showResponse) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("When you open a blocked feature", fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.instantFeatureBlock,
                                onClick = { viewModel.setInstantFeatureBlock(true) },
                                leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Go back") },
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
                                    Text("Edit · $summary")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (state.instantFeatureBlock) "Return immediately. App updates can change which features are detected." else "Complete a challenge for temporary access. Detection depends on the app layout.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (customAppRules.isNotEmpty()) {
            item { Text("App limits & locks", style = MaterialTheme.typography.titleMedium) }
            items(customAppRules.sortedByDescending { it.isEnabled }, key = { it.id }) { rule ->
                BlockRuleCard(
                    rule = rule,
                    onToggle = { viewModel.toggleRule(rule) },
                    onEdit = { viewModel.openEditRuleDialog(rule) },
                    onNuclear = { viewModel.openNuclearDialog(rule) },
                    onDelete = { viewModel.deleteRule(rule) }
                )
            }
        }
        val enabled = state.rules.filter { it.isEnabled }.map { it.packageName }.toSet()
        val platforms = listOf("com.instagram.android", "com.google.android.youtube", "com.snapchat.android", "com.facebook.katana", "com.twitter.android", "com.reddit.frontpage")
        val ordered = platforms.sortedByDescending { it in enabled || (it == "com.instagram.android" && state.instagramDmsOnly) }
        ordered.forEachIndexed { index, pkg ->
            if (index == 0 || (pkg !in enabled && ordered[index - 1] in enabled)) {
                item { Text(if (pkg in enabled) "Your apps" else "More apps", style = MaterialTheme.typography.titleMedium) }
            }
            item(key = pkg) {
                when (pkg) {
                    "com.instagram.android" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        val activeCount = targets.size + (if (state.instagramDmsOnly) 1 else 0) + (if (isFull) 1 else 0)

                        PlatformShieldCard("Instagram", "IG", Color(0xFFE1306C), activeCount, false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.Movie, "Block Reels", "Blocks Reels tab & full-screen Reels player",
                                FeatureTarget.REELS in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.REELS, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Explore, "Block Explore Page", "Blocks Search & Explore discovery grid",
                                FeatureTarget.EXPLORE in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.EXPLORE, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.AutoStories, "Block Stories", "Blocks full-screen Story & Highlight viewer",
                                FeatureTarget.STORIES in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.STORIES, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.DynamicFeed, "Block Home Feed", "Blocks endless Home feed scrolling",
                                FeatureTarget.FEED in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Instagram", FeatureTarget.FEED, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.ChatBubbleOutline, "DMs-Only Mode", "Jumps straight to DMs & blocks Reels/Explore/Stories",
                                state.instagramDmsOnly, !isFull
                            ) { viewModel.setInstagramDmsOnly(it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire Instagram App", "Locks whole app (customize challenge below in App Walls)",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "Instagram", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "Instagram") }
                        }
                    }
                    "com.google.android.youtube" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        val activeCount = targets.size + (if (state.youtubeStudyMode) 1 else 0) +
                            (if (state.youtubeAutoSkipAds) 1 else 0) + (if (isFull) 1 else 0)
                        var whitelistDraft by remember(state.youtubeWhitelistKeywords) { mutableStateOf(state.youtubeWhitelistKeywords) }

                        PlatformShieldCard("YouTube", "YT", Color(0xFFFF0000), activeCount, false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.SlowMotionVideo, "Block Shorts", "Blocks Shorts tab & player, keeps normal videos working",
                                FeatureTarget.SHORTS in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.SHORTS, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.FastForward, "Auto-Skip YouTube Ads",
                                "Uses Accessibility to tap 'Skip' automatically when skippable ads become ready",
                                state.youtubeAutoSkipAds, !isFull
                            ) { viewModel.setYoutubeAutoSkipAds(it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Explore, "Block Explore / Trending", "Blocks YouTube Explore discovery tab",
                                FeatureTarget.EXPLORE in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.EXPLORE, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.AutoMirrored.Filled.Comment, "Block Comments", "Closes YouTube comment drawer automatically",
                                FeatureTarget.COMMENTS in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "YouTube", FeatureTarget.COMMENTS, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.School, "YouTube Study Mode", "Blocks Shorts/Explore & non-study videos using whitelist",
                                state.youtubeStudyMode, !isFull
                            ) { viewModel.setYoutubeStudyMode(it) }
                            if (state.youtubeStudyMode) {
                                OutlinedTextField(
                                    value = whitelistDraft,
                                    onValueChange = { whitelistDraft = it },
                                    label = { Text("Study keywords (comma-separated)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                                    trailingIcon = {
                                        IconButton(onClick = { viewModel.setYoutubeWhitelist(whitelistDraft) }) {
                                            Icon(Icons.Default.Save, contentDescription = "Save whitelist")
                                        }
                                    }
                                )
                            }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire YouTube App", "Locks whole app (customize challenge below in App Walls)",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "YouTube", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "YouTube") }
                        }
                    }
                    "com.snapchat.android" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        PlatformShieldCard("Snapchat", "SC", Color(0xFFE6C600), targets.size + (if (isFull) 1 else 0), false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.PlayCircle, "Block Spotlight & Discover", "Keeps Snaps & Chat working",
                                FeatureTarget.FEED in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Snapchat", FeatureTarget.FEED, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire Snapchat App", "Full app lock",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "Snapchat", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "Snapchat") }
                        }
                    }
                    "com.facebook.katana" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        PlatformShieldCard("Facebook", "FB", Color(0xFF1877F2), targets.size + (if (isFull) 1 else 0), false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.Movie, "Block Facebook Reels", "Blocks short-form video loops",
                                FeatureTarget.REELS in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.REELS, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.AutoStories, "Block Facebook Stories", "Blocks full-screen Story viewer",
                                FeatureTarget.STORIES in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.STORIES, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.DynamicFeed, "Block News Feed", "Blocks infinite scroll timeline",
                                FeatureTarget.FEED in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Facebook", FeatureTarget.FEED, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire Facebook App", "Full app lock",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "Facebook", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "Facebook") }
                        }
                    }
                    "com.twitter.android" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        PlatformShieldCard("X (Twitter)", "X", Color(0xFF475569), targets.size + (if (isFull) 1 else 0), false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.DynamicFeed, "Block For You Feed", "Blocks algorithmic For You tab",
                                FeatureTarget.FEED in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "X", FeatureTarget.FEED, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Explore, "Block Trending & Explore", "Blocks Search/Trending feeds",
                                FeatureTarget.EXPLORE in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "X", FeatureTarget.EXPLORE, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire X App", "Full app lock",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "X", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "X") }
                        }
                    }
                    "com.reddit.frontpage" -> {
                        val isFull = pkg in fullEnabledPkgs
                        val targets = featureRulesByPkg[pkg] ?: emptySet()
                        PlatformShieldCard("Reddit", "R", Color(0xFFFF4500), targets.size + (if (isFull) 1 else 0), false, pkg, targets, isFull) {
                            FeatureToggleRow(
                                Icons.Default.Whatshot, "Block Popular & Watch", "Blocks Popular/Watch feeds",
                                FeatureTarget.FEED in targets, !isFull
                            ) { viewModel.togglePlatformFeature(pkg, "Reddit", FeatureTarget.FEED, it) }
                            HorizontalDivider()
                            FeatureToggleRow(
                                Icons.Default.Lock, "Block Entire Reddit App", "Full app lock",
                                isFull, isDanger = true
                            ) { viewModel.togglePlatformFullBlock(pkg, "Reddit", it) }
                            PlatformCustomWallLink { viewModel.openCustomWallForPlatform(pkg, "Reddit") }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
