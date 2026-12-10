package com.focusforge.ui.blocks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusforge.domain.model.SiteCategory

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

        if (state.showAddSiteDialog || state.editingSite != null) {
            SiteRuleEditorDialog(
                existingSite = state.editingSite,
                onDismiss = {
                    viewModel.hideAddSiteDialog()
                    viewModel.closeEditSiteDialog()
                },
                onSave = { pattern, cat, challenge, hold, steps, mathOp, mathDiff, sentence, start, end, days, strict, snapBack ->
                    val existing = state.editingSite
                    if (existing != null) {
                        viewModel.updateBlockedSite(
                            existing, pattern, cat, challenge, hold, steps,
                            mathOp, mathDiff, sentence, start, end, days, strict, snapBack
                        )
                    } else {
                        viewModel.addBlockedSite(
                            pattern, cat, challenge, hold, steps,
                            mathOp, mathDiff, sentence, start, end, days, strict, snapBack
                        )
                    }
                }
            )
        }

        state.nuclearTargetRule?.let { rule ->
            NuclearLockDialog(
                targetName = rule.appName,
                onDismiss = { viewModel.closeNuclearDialog() },
                onActivate = { hours -> viewModel.activateNuclearMode(rule, hours) }
            )
        }

        state.nuclearTargetSite?.let { site ->
            NuclearLockDialog(
                targetName = site.pattern,
                onDismiss = { viewModel.closeNuclearSiteDialog() },
                onActivate = { hours -> viewModel.activateNuclearModeForSite(site, hours) }
            )
        }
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
                            "Best-effort offline URL bar inspection across major mobile browsers",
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
            BlockedSiteCard(
                site = site,
                onToggle = { viewModel.toggleSite(site) },
                onEdit = { viewModel.openEditSiteDialog(site) },
                onNuclear = { viewModel.openNuclearSiteDialog(site) },
                onDelete = { viewModel.deleteSite(site) }
            )
        }
    }
}
