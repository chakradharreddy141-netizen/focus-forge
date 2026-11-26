package com.focusforge.ui.blocks

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.*
import com.focusforge.service.BlockForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject

data class InstalledApp(
    val packageName: String,
    val appName: String
)

data class BlocksUiState(
    val rules: List<BlockRule> = emptyList(),
    val sites: List<BlockedSite> = emptyList(),
    val installedApps: List<InstalledApp> = emptyList(),
    val showAddRuleDialog: Boolean = false,
    val editingRule: BlockRule? = null,
    val showAddSiteDialog: Boolean = false,
    val nuclearTargetRule: BlockRule? = null,
    val instagramDmsOnly: Boolean = false,
    val youtubeStudyMode: Boolean = false,
    val youtubeWhitelistKeywords: String = "",
    val instantFeatureBlock: Boolean = true,
    val adultSiteShield: Boolean = false,
    val statusBanner: String? = null
)

@HiltViewModel
class BlocksViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val blockRuleDao: BlockRuleDao,
    private val blockedSiteDao: BlockedSiteDao,
    private val preferences: FocusForgePreferences,
    private val unlockSessionManager: UnlockSessionManager
) : ViewModel() {

    private val _showAddRuleDialog = MutableStateFlow(false)
    private val _editingRule = MutableStateFlow<BlockRule?>(null)
    private val _showAddSiteDialog = MutableStateFlow(false)
    private val _nuclearTargetRule = MutableStateFlow<BlockRule?>(null)
    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val dialogState = combine(
        _showAddRuleDialog,
        _showAddSiteDialog,
        _nuclearTargetRule,
        _installedApps,
        _statusBanner
    ) { addRule, addSite, nuclearRule, apps, banner ->
        listOf(addRule, addSite, nuclearRule, apps, banner)
    }

    val uiState: StateFlow<BlocksUiState> = combine(
        blockRuleDao.getAllRules(),
        blockedSiteDao.getAllSites(),
        preferences.settings,
        dialogState,
        _editingRule
    ) { rules, sites, settings, d, editingRule ->
        @Suppress("UNCHECKED_CAST")
        BlocksUiState(
            rules = rules,
            sites = sites,
            installedApps = d[3] as List<InstalledApp>,
            showAddRuleDialog = d[0] as Boolean,
            editingRule = editingRule,
            showAddSiteDialog = d[1] as Boolean,
            nuclearTargetRule = d[2] as BlockRule?,
            instagramDmsOnly = settings.instagramDmsOnly,
            youtubeStudyMode = settings.youtubeStudyMode,
            youtubeWhitelistKeywords = settings.youtubeWhitelistKeywords,
            instantFeatureBlock = settings.instantFeatureBlock,
            adultSiteShield = settings.adultSiteShieldEnabled,
            statusBanner = d[4] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BlocksUiState()
    )

    init {
        loadLaunchableApps()
    }

    private fun loadLaunchableApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val apps = resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString() ?: pkg
                    InstalledApp(packageName = pkg, appName = label)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }
            _installedApps.value = apps
        }
    }

    fun showAddRuleDialog() {
        _editingRule.value = null
        _showAddRuleDialog.value = true
    }
    fun hideAddRuleDialog() { _showAddRuleDialog.value = false }
    fun openEditRuleDialog(rule: BlockRule) {
        if (isLocked(rule)) {
            _statusBanner.value = "Cannot edit ${rule.appName} while Nuclear lock is active."
            return
        }
        _showAddRuleDialog.value = false
        _editingRule.value = rule
    }
    fun closeEditRuleDialog() { _editingRule.value = null }
    fun showAddSiteDialog() { _showAddSiteDialog.value = true }
    fun hideAddSiteDialog() { _showAddSiteDialog.value = false }
    fun openNuclearDialog(rule: BlockRule) { _nuclearTargetRule.value = rule }
    fun closeNuclearDialog() { _nuclearTargetRule.value = null }
    fun clearBanner() { _statusBanner.value = null }

    /**
     * Toggles a single WallHabit-style feature switch (e.g., Instagram Reels, YouTube Shorts).
     * Never blocks the whole app when toggling a feature!
     */
    fun togglePlatformFeature(
        packageName: String,
        appName: String,
        feature: FeatureTarget,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val existingList = blockRuleDao.getAllRulesOnce().filter { it.packageName == packageName }
            val current = existingList.firstOrNull()
            if (current != null && isLocked(current)) {
                _statusBanner.value = "$appName is locked by Nuclear Mode."
                return@launch
            }

            // Clean up any duplicate rules for this platform
            existingList.drop(1).forEach { blockRuleDao.deleteRule(it) }

            val currentTargets = current?.featureTargets?.toMutableSet() ?: mutableSetOf()
            if (enabled) currentTargets.add(feature) else currentTargets.remove(feature)

            if (current == null) {
                if (enabled) {
                    blockRuleDao.insertRule(
                        BlockRule(
                            packageName = packageName,
                            appName = appName,
                            blockType = BlockType.FEATURE_ONLY,
                            featureTargets = currentTargets.toList(),
                            unlockChallenge = UnlockChallenge.HOLD,
                            holdDurationSec = 7,
                            isEnabled = true
                        )
                    )
                    ensureForegroundService()
                }
            } else {
                val updatedType = if (current.blockType == BlockType.FULL_APP && !enabled) {
                    BlockType.FULL_APP
                } else {
                    BlockType.FEATURE_ONLY
                }
                val stillEnabled = currentTargets.isNotEmpty() || updatedType == BlockType.FULL_APP
                blockRuleDao.updateRule(
                    current.copy(
                        blockType = if (enabled) BlockType.FEATURE_ONLY else updatedType,
                        featureTargets = currentTargets.toList(),
                        isEnabled = stillEnabled
                    )
                )
                if (stillEnabled) ensureForegroundService()
            }
        }
    }

    /**
     * Toggles blocking the ENTIRE app (separate from individual feature switches).
     */
    fun togglePlatformFullBlock(
        packageName: String,
        appName: String,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val existingList = blockRuleDao.getAllRulesOnce().filter { it.packageName == packageName }
            val current = existingList.firstOrNull()
            if (current != null && isLocked(current)) {
                _statusBanner.value = "$appName is locked by Nuclear Mode."
                return@launch
            }
            existingList.drop(1).forEach { blockRuleDao.deleteRule(it) }

            if (current == null) {
                if (enabled) {
                    blockRuleDao.insertRule(
                        BlockRule(
                            packageName = packageName,
                            appName = appName,
                            blockType = BlockType.FULL_APP,
                            unlockChallenge = UnlockChallenge.HOLD,
                            holdDurationSec = 7,
                            isEnabled = true
                        )
                    )
                    ensureForegroundService()
                }
            } else {
                if (enabled) {
                    blockRuleDao.updateRule(
                        current.copy(blockType = BlockType.FULL_APP, isEnabled = true)
                    )
                    ensureForegroundService()
                } else {
                    // Preserve any checked feature targets if they exist, otherwise disable
                    val hasFeatures = current.featureTargets.isNotEmpty()
                    blockRuleDao.updateRule(
                        current.copy(
                            blockType = BlockType.FEATURE_ONLY,
                            isEnabled = hasFeatures
                        )
                    )
                }
            }
        }
    }

    fun addRule(
        packageName: String,
        appName: String,
        blockType: BlockType,
        featureTargets: List<FeatureTarget>,
        challenge: UnlockChallenge,
        holdDuration: Int,
        dailyBudgetMinutes: Int?,
        scheduleStart: LocalTime?,
        scheduleEnd: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        isStrictMode: Boolean
    ) {
        viewModelScope.launch {
            blockRuleDao.insertRule(
                BlockRule(
                    packageName = packageName,
                    appName = appName,
                    blockType = blockType,
                    featureTargets = featureTargets,
                    unlockChallenge = challenge,
                    holdDurationSec = holdDuration,
                    dailyBudgetMinutes = dailyBudgetMinutes,
                    scheduleStart = scheduleStart,
                    scheduleEnd = scheduleEnd,
                    daysOfWeek = daysOfWeek,
                    isStrictMode = isStrictMode
                )
            )
            _showAddRuleDialog.value = false
            ensureForegroundService()
        }
    }

    fun updateRule(
        existing: BlockRule,
        blockType: BlockType,
        featureTargets: List<FeatureTarget>,
        challenge: UnlockChallenge,
        holdDuration: Int,
        dailyBudgetMinutes: Int?,
        scheduleStart: LocalTime?,
        scheduleEnd: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        isStrictMode: Boolean
    ) {
        if (isLocked(existing)) {
            _statusBanner.value = "Cannot edit ${existing.appName} while Nuclear lock is active."
            _editingRule.value = null
            return
        }
        viewModelScope.launch {
            blockRuleDao.updateRule(
                existing.copy(
                    blockType = blockType,
                    featureTargets = featureTargets,
                    unlockChallenge = challenge,
                    holdDurationSec = holdDuration,
                    dailyBudgetMinutes = dailyBudgetMinutes,
                    scheduleStart = scheduleStart,
                    scheduleEnd = scheduleEnd,
                    daysOfWeek = daysOfWeek,
                    isStrictMode = isStrictMode
                )
            )
            _editingRule.value = null
            ensureForegroundService()
        }
    }

    fun toggleRule(rule: BlockRule) {
        if (isLocked(rule)) {
            _statusBanner.value = "${rule.appName} is locked by Nuclear Mode."
            return
        }
        viewModelScope.launch {
            blockRuleDao.updateRule(rule.copy(isEnabled = !rule.isEnabled))
        }
    }

    fun deleteRule(rule: BlockRule) {
        if (isLocked(rule)) {
            _statusBanner.value = "Cannot delete ${rule.appName} while Nuclear lock is active."
            return
        }
        viewModelScope.launch {
            blockRuleDao.deleteRule(rule)
        }
    }

    fun activateNuclearMode(rule: BlockRule, hours: Int) {
        viewModelScope.launch {
            val expiresAt = Instant.now().plusSeconds(hours * 3600L)
            blockRuleDao.updateRule(
                rule.copy(
                    isEnabled = true,
                    isNuclearMode = true,
                    nuclearExpiresAt = expiresAt
                )
            )
            unlockSessionManager.revokeAll()
            _nuclearTargetRule.value = null
            _statusBanner.value = "Nuclear Mode active for ${rule.appName} (${hours}h)."
        }
    }

    fun addBlockedSite(pattern: String, category: SiteCategory) {
        val clean = pattern.trim().lowercase()
        if (clean.isBlank()) return
        viewModelScope.launch {
            blockedSiteDao.insertSite(BlockedSite(pattern = clean, category = category))
            _showAddSiteDialog.value = false
        }
    }

    fun addSitePreset(category: SiteCategory) {
        val presets = when (category) {
            SiteCategory.SOCIAL -> listOf("instagram.com", "tiktok.com", "youtube.com/shorts", "reddit.com", "x.com")
            SiteCategory.NEWS_GAMING -> listOf("twitch.tv", "9gag.com", "buzzfeed.com")
            SiteCategory.ADULT -> listOf("pornhub.com", "xvideos.com", "onlyfans.com")
            SiteCategory.CUSTOM -> emptyList()
        }
        viewModelScope.launch {
            val existing = blockedSiteDao.getAllSitesOnce().map { it.pattern.lowercase() }.toSet()
            presets.filter { it !in existing }.forEach {
                blockedSiteDao.insertSite(BlockedSite(pattern = it, category = category))
            }
        }
    }

    fun toggleSite(site: BlockedSite) {
        viewModelScope.launch {
            blockedSiteDao.updateSite(site.copy(isEnabled = !site.isEnabled))
        }
    }

    fun deleteSite(site: BlockedSite) {
        viewModelScope.launch {
            blockedSiteDao.deleteSite(site)
        }
    }

    fun setInstagramDmsOnly(enabled: Boolean) {
        viewModelScope.launch { preferences.setInstagramDmsOnly(enabled) }
    }

    fun setYoutubeStudyMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setYoutubeStudyMode(enabled) }
    }

    fun setYoutubeWhitelist(csv: String) {
        viewModelScope.launch {
            preferences.setYoutubeWhitelistKeywords(csv)
            _statusBanner.value = "YouTube study whitelist saved."
        }
    }

    fun setInstantFeatureBlock(enabled: Boolean) {
        viewModelScope.launch { preferences.setInstantFeatureBlock(enabled) }
    }

    fun setAdultSiteShield(enabled: Boolean) {
        viewModelScope.launch { preferences.setAdultSiteShield(enabled) }
    }

    private fun ensureForegroundService() {
        runCatching {
            context.startForegroundService(Intent(context, BlockForegroundService::class.java))
        }
    }

    private fun isLocked(rule: BlockRule): Boolean {
        if (!rule.isEnabled) return false
        if (rule.isNuclearMode) {
            val exp = rule.nuclearExpiresAt
            if (exp == null || Instant.now().isBefore(exp)) return true
        }
        return false
    }
}
