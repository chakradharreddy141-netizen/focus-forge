package com.focusforge.ui.blocks

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BehaviorEventDao
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.*
import com.focusforge.service.BlockForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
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
    val preselectedApp: InstalledApp? = null,
    val editingRule: BlockRule? = null,
    val showAddSiteDialog: Boolean = false,
    val editingSite: BlockedSite? = null,
    val showFeatureChallengeDialog: Boolean = false,
    val nuclearTargetRule: BlockRule? = null,
    val nuclearTargetSite: BlockedSite? = null,
    val instagramDmsOnly: Boolean = false,
    val youtubeStudyMode: Boolean = false,
    val youtubeAutoSkipAds: Boolean = false,
    val youtubeWhitelistKeywords: String = "",
    val instantFeatureBlock: Boolean = true,
    val featureChallengeType: UnlockChallenge = UnlockChallenge.HOLD,
    val featureHoldSec: Int = 7,
    val featureTargetSteps: Int = 15,
    val featureMathOp: MathOperation = MathOperation.ADDITION,
    val featureMathDiff: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
    val featureCustomSentence: String = "",
    val adultSiteShield: Boolean = false,
    val statusBanner: String? = null
)

@HiltViewModel
class BlocksViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val blockRuleDao: BlockRuleDao,
    private val blockedSiteDao: BlockedSiteDao,
    private val behaviorEventDao: BehaviorEventDao,
    private val preferences: FocusForgePreferences,
    private val unlockSessionManager: UnlockSessionManager
) : ViewModel() {

    private val _showAddRuleDialog = MutableStateFlow(false)
    private val _preselectedApp = MutableStateFlow<InstalledApp?>(null)
    private val _editingRule = MutableStateFlow<BlockRule?>(null)
    private val _showAddSiteDialog = MutableStateFlow(false)
    private val _editingSite = MutableStateFlow<BlockedSite?>(null)
    private val _showFeatureChallengeDialog = MutableStateFlow(false)
    private val _nuclearTargetRule = MutableStateFlow<BlockRule?>(null)
    private val _nuclearTargetSite = MutableStateFlow<BlockedSite?>(null)
    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val _statusBanner = MutableStateFlow<String?>(null)

    private data class DialogBundle(
        val showAddRule: Boolean,
        val preselectedApp: InstalledApp?,
        val editingRule: BlockRule?,
        val siteDialogs: Triple<Boolean, BlockedSite?, BlockedSite?>,
        val showFeatureChallenge: Boolean,
        val nuclearTargetRule: BlockRule?,
        val installedApps: List<InstalledApp>,
        val banner: String?
    )

    private val siteDialogsFlow = combine(
        _showAddSiteDialog,
        _editingSite,
        _nuclearTargetSite
    ) { addSite, editSite, nuclearSite ->
        Triple(addSite, editSite, nuclearSite)
    }

    private val dialogState = combine(
        _showAddRuleDialog,
        _preselectedApp,
        _editingRule,
        siteDialogsFlow,
        _showFeatureChallengeDialog,
        _nuclearTargetRule,
        _installedApps,
        _statusBanner
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        DialogBundle(
            showAddRule = arr[0] as Boolean,
            preselectedApp = arr[1] as InstalledApp?,
            editingRule = arr[2] as BlockRule?,
            siteDialogs = arr[3] as Triple<Boolean, BlockedSite?, BlockedSite?>,
            showFeatureChallenge = arr[4] as Boolean,
            nuclearTargetRule = arr[5] as BlockRule?,
            installedApps = arr[6] as List<InstalledApp>,
            banner = arr[7] as String?
        )
    }

    val uiState: StateFlow<BlocksUiState> = combine(
        blockRuleDao.getAllRules(),
        blockedSiteDao.getAllSites(),
        preferences.settings,
        dialogState
    ) { rules, sites, settings, d ->
        BlocksUiState(
            rules = rules,
            sites = sites,
            installedApps = d.installedApps,
            showAddRuleDialog = d.showAddRule,
            preselectedApp = d.preselectedApp,
            editingRule = d.editingRule,
            showAddSiteDialog = d.siteDialogs.first,
            editingSite = d.siteDialogs.second,
            showFeatureChallengeDialog = d.showFeatureChallenge,
            nuclearTargetRule = d.nuclearTargetRule,
            nuclearTargetSite = d.siteDialogs.third,
            instagramDmsOnly = settings.instagramDmsOnly,
            youtubeStudyMode = settings.youtubeStudyMode,
            youtubeAutoSkipAds = settings.youtubeAutoSkipAds,
            youtubeWhitelistKeywords = settings.youtubeWhitelistKeywords,
            instantFeatureBlock = settings.instantFeatureBlock,
            featureChallengeType = settings.featureChallengeType,
            featureHoldSec = settings.featureHoldSec,
            featureTargetSteps = settings.featureTargetSteps,
            featureMathOp = settings.featureMathOp,
            featureMathDiff = settings.featureMathDiff,
            featureCustomSentence = settings.featureCustomSentence,
            adultSiteShield = settings.adultSiteShieldEnabled,
            statusBanner = d.banner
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
            val discovered = resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString() ?: pkg
                    InstalledApp(packageName = pkg, appName = label)
                }
                .associateBy { it.packageName }
                .toMutableMap()

            // Ensure popular platforms are always selectable if installed even if launcher alias differs
            val knownPlatforms = listOf(
                "com.google.android.youtube" to "YouTube",
                "com.instagram.android" to "Instagram",
                "com.twitter.android" to "X",
                "com.facebook.katana" to "Facebook",
                "com.snapchat.android" to "Snapchat",
                "com.reddit.frontpage" to "Reddit"
            )
            for ((pkg, fallbackName) in knownPlatforms) {
                if (pkg !in discovered) {
                    runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        val label = pm.getApplicationLabel(info)?.toString() ?: fallbackName
                        discovered[pkg] = InstalledApp(pkg, label)
                    }
                }
            }

            _installedApps.value = discovered.values.sortedBy { it.appName.lowercase() }
        }
    }

    fun showAddRuleDialog(preselected: InstalledApp? = null) {
        _editingRule.value = null
        _preselectedApp.value = preselected
        _showAddRuleDialog.value = true
    }

    fun openCustomWallForPlatform(packageName: String, appName: String) {
        viewModelScope.launch {
            val existingWhole = blockRuleDao.getAllRulesOnce().firstOrNull {
                it.packageName == packageName &&
                    (it.blockType == BlockType.FULL_APP || it.blockType == BlockType.TIME_BUDGET)
            }
            if (existingWhole != null) {
                openEditRuleDialog(existingWhole)
            } else {
                showAddRuleDialog(InstalledApp(packageName, appName))
            }
        }
    }

    fun hideAddRuleDialog() {
        _showAddRuleDialog.value = false
        _preselectedApp.value = null
    }

    fun openEditRuleDialog(rule: BlockRule) {
        if (isLocked(rule)) {
            _statusBanner.value = "Cannot edit ${rule.appName} while Nuclear lock is active."
            return
        }
        _showAddRuleDialog.value = false
        _preselectedApp.value = null
        _editingRule.value = rule
    }

    fun closeEditRuleDialog() { _editingRule.value = null }
    fun showAddSiteDialog() {
        _editingSite.value = null
        _showAddSiteDialog.value = true
    }
    fun hideAddSiteDialog() { _showAddSiteDialog.value = false }
    fun openEditSiteDialog(site: BlockedSite) {
        if (isSiteLocked(site)) {
            _statusBanner.value = "Cannot edit ${site.pattern} while Nuclear lock is active."
            return
        }
        _showAddSiteDialog.value = false
        _editingSite.value = site
    }
    fun closeEditSiteDialog() { _editingSite.value = null }
    fun showFeatureChallengeDialog() { _showFeatureChallengeDialog.value = true }
    fun hideFeatureChallengeDialog() { _showFeatureChallengeDialog.value = false }
    fun openNuclearDialog(rule: BlockRule) { _nuclearTargetRule.value = rule }
    fun closeNuclearDialog() { _nuclearTargetRule.value = null }
    fun openNuclearSiteDialog(site: BlockedSite) { _nuclearTargetSite.value = site }
    fun closeNuclearSiteDialog() { _nuclearTargetSite.value = null }
    fun clearBanner() { _statusBanner.value = null }

    /**
     * Toggles a single platform feature switch (e.g., Instagram Reels, YouTube Shorts).
     * Operates strictly on FEATURE_ONLY rules so FULL_APP / TIME_BUDGET rules are never overwritten.
     */
    fun togglePlatformFeature(
        packageName: String,
        appName: String,
        feature: FeatureTarget,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val allForPkg = blockRuleDao.getAllRulesOnce().filter { it.packageName == packageName }
            val featureRules = allForPkg.filter { it.blockType == BlockType.FEATURE_ONLY }
            val current = featureRules.firstOrNull()
            if (current != null && isLocked(current)) {
                _statusBanner.value = "$appName feature shield is locked by Nuclear Mode."
                return@launch
            }

            featureRules.drop(1).forEach { blockRuleDao.deleteRule(it) }

            val currentTargets = current?.featureTargets?.toMutableSet() ?: mutableSetOf()
            if (enabled) currentTargets.add(feature) else currentTargets.remove(feature)

            val settings = preferences.getSnapshot()

            if (current == null) {
                if (enabled) {
                    blockRuleDao.insertRule(
                        BlockRule(
                            packageName = packageName,
                            appName = appName,
                            blockType = BlockType.FEATURE_ONLY,
                            featureTargets = currentTargets.toList(),
                            unlockChallenge = settings.featureChallengeType,
                            holdDurationSec = settings.featureHoldSec,
                            targetSteps = settings.featureTargetSteps,
                            mathOperation = settings.featureMathOp,
                            mathDifficulty = settings.featureMathDiff,
                            customSentence = settings.featureCustomSentence,
                            isEnabled = true
                        )
                    )
                    ensureForegroundService()
                }
            } else {
                if (currentTargets.isEmpty()) {
                    blockRuleDao.deleteRule(current)
                } else {
                    blockRuleDao.updateRule(
                        current.copy(
                            featureTargets = currentTargets.toList(),
                            isEnabled = true
                        )
                    )
                    ensureForegroundService()
                }
            }

            recordBehaviorEvent(
                type = if (enabled) BehaviorEventType.BLOCK_ENABLED else BehaviorEventType.BLOCK_DISABLED,
                packageName = packageName,
                appName = appName,
                detail = "FEATURE:${feature.name}"
            )
        }
    }

    /**
     * Toggles blocking the ENTIRE app from Platform Cards.
     * Operates strictly on FULL_APP rules and cleans up any active FULL_APP rows when disabled.
     */
    fun togglePlatformFullBlock(
        packageName: String,
        appName: String,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val fullRules = blockRuleDao.getAllRulesOnce().filter {
                it.packageName == packageName && it.blockType == BlockType.FULL_APP
            }
            if (fullRules.any { isLocked(it) }) {
                _statusBanner.value = "$appName is locked by Nuclear Mode."
                return@launch
            }

            if (enabled) {
                val primary = fullRules.firstOrNull()
                fullRules.drop(1).forEach { blockRuleDao.deleteRule(it) }
                if (primary == null) {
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
                } else {
                    blockRuleDao.updateRule(primary.copy(isEnabled = true))
                }
                ensureForegroundService()
                recordBehaviorEvent(BehaviorEventType.BLOCK_ENABLED, packageName, appName, "FULL_APP")
            } else {
                fullRules.forEach { rule ->
                    blockRuleDao.updateRule(rule.copy(isEnabled = false))
                }
                recordBehaviorEvent(BehaviorEventType.BLOCK_DISABLED, packageName, appName, "FULL_APP")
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
        targetSteps: Int,
        mathOperation: MathOperation,
        mathDifficulty: ChallengeDifficulty,
        customSentence: String,
        dailyBudgetMinutes: Int?,
        scheduleStart: LocalTime?,
        scheduleEnd: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        isStrictMode: Boolean
    ) {
        viewModelScope.launch {
            val allForPkg = blockRuleDao.getAllRulesOnce().filter { it.packageName == packageName }
            val matchingExisting = if (blockType == BlockType.FEATURE_ONLY) {
                allForPkg.firstOrNull { it.blockType == BlockType.FEATURE_ONLY }
            } else {
                allForPkg.firstOrNull { it.blockType != BlockType.FEATURE_ONLY }
            }

            if (matchingExisting != null && isLocked(matchingExisting)) {
                _statusBanner.value = "Cannot replace ${matchingExisting.appName} while Nuclear lock is active."
                _showAddRuleDialog.value = false
                return@launch
            }

            if (matchingExisting != null) {
                blockRuleDao.updateRule(
                    matchingExisting.copy(
                        appName = appName,
                        blockType = blockType,
                        featureTargets = featureTargets,
                        unlockChallenge = challenge,
                        holdDurationSec = holdDuration,
                        targetSteps = targetSteps,
                        mathOperation = mathOperation,
                        mathDifficulty = mathDifficulty,
                        customSentence = customSentence.trim(),
                        dailyBudgetMinutes = dailyBudgetMinutes,
                        scheduleStart = scheduleStart,
                        scheduleEnd = scheduleEnd,
                        daysOfWeek = daysOfWeek,
                        isStrictMode = isStrictMode,
                        isEnabled = true
                    )
                )
            } else {
                blockRuleDao.insertRule(
                    BlockRule(
                        packageName = packageName,
                        appName = appName,
                        blockType = blockType,
                        featureTargets = featureTargets,
                        unlockChallenge = challenge,
                        holdDurationSec = holdDuration,
                        targetSteps = targetSteps,
                        mathOperation = mathOperation,
                        mathDifficulty = mathDifficulty,
                        customSentence = customSentence.trim(),
                        dailyBudgetMinutes = dailyBudgetMinutes,
                        scheduleStart = scheduleStart,
                        scheduleEnd = scheduleEnd,
                        daysOfWeek = daysOfWeek,
                        isStrictMode = isStrictMode
                    )
                )
            }

            _showAddRuleDialog.value = false
            _preselectedApp.value = null
            ensureForegroundService()
            recordBehaviorEvent(
                type = BehaviorEventType.BLOCK_ADDED,
                packageName = packageName,
                appName = appName,
                detail = "${blockType.name}:${challenge.name}"
            )
        }
    }

    fun updateRule(
        existing: BlockRule,
        blockType: BlockType,
        featureTargets: List<FeatureTarget>,
        challenge: UnlockChallenge,
        holdDuration: Int,
        targetSteps: Int,
        mathOperation: MathOperation,
        mathDifficulty: ChallengeDifficulty,
        customSentence: String,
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
                    targetSteps = targetSteps,
                    mathOperation = mathOperation,
                    mathDifficulty = mathDifficulty,
                    customSentence = customSentence.trim(),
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
        val nextEnabled = !rule.isEnabled
        viewModelScope.launch {
            blockRuleDao.updateRule(rule.copy(isEnabled = nextEnabled))
            recordBehaviorEvent(
                type = if (nextEnabled) BehaviorEventType.BLOCK_ENABLED else BehaviorEventType.BLOCK_DISABLED,
                packageName = rule.packageName,
                appName = rule.appName,
                detail = rule.blockType.name
            )
        }
    }

    fun deleteRule(rule: BlockRule) {
        if (isLocked(rule)) {
            _statusBanner.value = "Cannot delete ${rule.appName} while Nuclear lock is active."
            return
        }
        viewModelScope.launch {
            blockRuleDao.deleteRule(rule)
            recordBehaviorEvent(
                type = BehaviorEventType.BLOCK_REMOVED,
                packageName = rule.packageName,
                appName = rule.appName,
                detail = "${rule.blockType.name} cleared"
            )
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

    fun saveFeatureChallengeConfig(
        challenge: UnlockChallenge,
        holdSec: Int,
        targetSteps: Int,
        mathOp: MathOperation,
        mathDiff: ChallengeDifficulty,
        customSentence: String
    ) {
        viewModelScope.launch {
            preferences.setFeatureChallengeConfig(
                challenge = challenge,
                holdSec = holdSec,
                targetSteps = targetSteps,
                mathOp = mathOp,
                mathDiff = mathDiff,
                customSentence = customSentence
            )
            // Keep existing platform feature shields synced with the selected friction challenge
            val featureRules = blockRuleDao.getAllRulesOnce().filter { it.blockType == BlockType.FEATURE_ONLY }
            featureRules.forEach { rule ->
                if (!isLocked(rule)) {
                    blockRuleDao.updateRule(
                        rule.copy(
                            unlockChallenge = challenge,
                            holdDurationSec = holdSec,
                            targetSteps = targetSteps,
                            mathOperation = mathOp,
                            mathDifficulty = mathDiff,
                            customSentence = customSentence.trim()
                        )
                    )
                }
            }
            _showFeatureChallengeDialog.value = false
            _statusBanner.value = "Feature shield challenge updated."
        }
    }

    fun addBlockedSite(
        pattern: String,
        category: SiteCategory,
        challenge: UnlockChallenge,
        holdDurationSec: Int,
        targetSteps: Int,
        mathOperation: MathOperation,
        mathDifficulty: ChallengeDifficulty,
        customSentence: String,
        scheduleStart: LocalTime?,
        scheduleEnd: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        isStrictMode: Boolean,
        snapBackToSafeUrl: Boolean = false
    ) {
        val clean = pattern.trim().lowercase()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val existing = blockedSiteDao.getAllSitesOnce().firstOrNull {
                it.pattern.trim().lowercase() == clean
            }
            if (existing != null && isSiteLocked(existing)) {
                _statusBanner.value = "Cannot replace ${existing.pattern} while Nuclear lock is active."
                _showAddSiteDialog.value = false
                return@launch
            }
            if (existing != null) {
                blockedSiteDao.updateSite(
                    existing.copy(
                        pattern = clean,
                        category = category,
                        unlockChallenge = challenge,
                        holdDurationSec = holdDurationSec,
                        targetSteps = targetSteps,
                        mathOperation = mathOperation,
                        mathDifficulty = mathDifficulty,
                        customSentence = customSentence.trim(),
                        scheduleStart = scheduleStart,
                        scheduleEnd = scheduleEnd,
                        daysOfWeek = daysOfWeek,
                        isStrictMode = isStrictMode,
                        snapBackToSafeUrl = snapBackToSafeUrl,
                        isEnabled = true
                    )
                )
            } else {
                blockedSiteDao.insertSite(
                    BlockedSite(
                        pattern = clean,
                        category = category,
                        unlockChallenge = challenge,
                        holdDurationSec = holdDurationSec,
                        targetSteps = targetSteps,
                        mathOperation = mathOperation,
                        mathDifficulty = mathDifficulty,
                        customSentence = customSentence.trim(),
                        scheduleStart = scheduleStart,
                        scheduleEnd = scheduleEnd,
                        daysOfWeek = daysOfWeek,
                        isStrictMode = isStrictMode,
                        snapBackToSafeUrl = snapBackToSafeUrl,
                        isEnabled = true
                    )
                )
            }
            _showAddSiteDialog.value = false
            ensureForegroundService()
            recordBehaviorEvent(
                type = BehaviorEventType.BLOCK_ADDED,
                packageName = "website:$clean",
                appName = clean,
                detail = "SITE:${challenge.name}"
            )
        }
    }

    fun updateBlockedSite(
        existing: BlockedSite,
        pattern: String,
        category: SiteCategory,
        challenge: UnlockChallenge,
        holdDurationSec: Int,
        targetSteps: Int,
        mathOperation: MathOperation,
        mathDifficulty: ChallengeDifficulty,
        customSentence: String,
        scheduleStart: LocalTime?,
        scheduleEnd: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        isStrictMode: Boolean,
        snapBackToSafeUrl: Boolean = false
    ) {
        if (isSiteLocked(existing)) {
            _statusBanner.value = "Cannot edit ${existing.pattern} while Nuclear lock is active."
            _editingSite.value = null
            return
        }
        val clean = pattern.trim().lowercase().ifBlank { existing.pattern }
        viewModelScope.launch {
            blockedSiteDao.updateSite(
                existing.copy(
                    pattern = clean,
                    category = category,
                    unlockChallenge = challenge,
                    holdDurationSec = holdDurationSec,
                    targetSteps = targetSteps,
                    mathOperation = mathOperation,
                    mathDifficulty = mathDifficulty,
                    customSentence = customSentence.trim(),
                    scheduleStart = scheduleStart,
                    scheduleEnd = scheduleEnd,
                    daysOfWeek = daysOfWeek,
                    isStrictMode = isStrictMode,
                    snapBackToSafeUrl = snapBackToSafeUrl
                )
            )
            _editingSite.value = null
            ensureForegroundService()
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
            presets.filter { it !in existing }.forEach { pat ->
                blockedSiteDao.insertSite(
                    BlockedSite(
                        pattern = pat,
                        category = category,
                        unlockChallenge = if (category == SiteCategory.ADULT) UnlockChallenge.NONE else UnlockChallenge.HOLD,
                        holdDurationSec = 7,
                        isStrictMode = category == SiteCategory.ADULT,
                        snapBackToSafeUrl = pat.contains("/")
                    )
                )
            }
            ensureForegroundService()
        }
    }

    fun toggleSite(site: BlockedSite) {
        if (isSiteLocked(site)) {
            _statusBanner.value = "${site.pattern} is locked by Nuclear Mode."
            return
        }
        val nextEnabled = !site.isEnabled
        viewModelScope.launch {
            blockedSiteDao.updateSite(site.copy(isEnabled = nextEnabled))
            recordBehaviorEvent(
                type = if (nextEnabled) BehaviorEventType.BLOCK_ENABLED else BehaviorEventType.BLOCK_DISABLED,
                packageName = "website:${site.pattern}",
                appName = site.pattern,
                detail = "SITE"
            )
        }
    }

    fun deleteSite(site: BlockedSite) {
        if (isSiteLocked(site)) {
            _statusBanner.value = "Cannot delete ${site.pattern} while Nuclear lock is active."
            return
        }
        viewModelScope.launch {
            blockedSiteDao.deleteSite(site)
            recordBehaviorEvent(
                type = BehaviorEventType.BLOCK_REMOVED,
                packageName = "website:${site.pattern}",
                appName = site.pattern,
                detail = "SITE cleared"
            )
        }
    }

    fun activateNuclearModeForSite(site: BlockedSite, hours: Int) {
        viewModelScope.launch {
            val expiresAt = Instant.now().plusSeconds(hours * 3600L)
            blockedSiteDao.updateSite(
                site.copy(
                    isEnabled = true,
                    isNuclearMode = true,
                    nuclearExpiresAt = expiresAt
                )
            )
            unlockSessionManager.revokeAll()
            _nuclearTargetSite.value = null
            _statusBanner.value = "Nuclear Mode active for ${site.pattern} (${hours}h)."
        }
    }

    fun setInstagramDmsOnly(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setInstagramDmsOnly(enabled)
            recordBehaviorEvent(
                type = if (enabled) BehaviorEventType.BLOCK_ENABLED else BehaviorEventType.BLOCK_DISABLED,
                packageName = "com.instagram.android",
                appName = "Instagram",
                detail = "DMS_ONLY"
            )
        }
    }

    fun setYoutubeStudyMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setYoutubeStudyMode(enabled)
            recordBehaviorEvent(
                type = if (enabled) BehaviorEventType.BLOCK_ENABLED else BehaviorEventType.BLOCK_DISABLED,
                packageName = "com.google.android.youtube",
                appName = "YouTube",
                detail = "STUDY_MODE"
            )
        }
    }

    fun setYoutubeAutoSkipAds(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setYoutubeAutoSkipAds(enabled)
        }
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

    private suspend fun recordBehaviorEvent(
        type: BehaviorEventType,
        packageName: String,
        appName: String,
        detail: String
    ) {
        behaviorEventDao.insertEvent(
            BehaviorEvent(
                eventType = type,
                packageName = packageName,
                appName = appName,
                detail = detail
            )
        )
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

    private fun isSiteLocked(site: BlockedSite): Boolean {
        if (!site.isEnabled) return false
        if (site.isNuclearMode) {
            val exp = site.nuclearExpiresAt
            if (exp == null || Instant.now().isBefore(exp)) return true
        }
        return false
    }
}
