package com.focusforge.service

import com.focusforge.ui.recordSignal
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import androidx.core.net.toUri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.detectors.ContentDetectorRegistry
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.FeatureTarget
import com.focusforge.domain.model.UnlockChallenge
import com.focusforge.domain.model.UsageLog
import com.focusforge.ui.overlay.BlockOverlayActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import java.lang.ref.WeakReference
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * Lightweight Accessibility event dispatcher.
 * Delegates tree matching to [AccessibilityNodeMatcher] and blocking rules to [BlockRuleEngine].
 */
@AndroidEntryPoint
class BlockAccessibilityService : AccessibilityService() {

    @Inject lateinit var blockRuleEngine: BlockRuleEngine
    @Inject lateinit var blockRuleDao: BlockRuleDao
    @Inject lateinit var planDao: com.focusforge.data.db.FocusPlanDao
    @Inject lateinit var behaviorDao: com.focusforge.data.db.BehaviorEventDao
    @Inject lateinit var usageLogDao: UsageLogDao
    @Inject lateinit var detectorRegistry: ContentDetectorRegistry
    @Inject lateinit var preferences: FocusForgePreferences
    @Inject lateinit var unlockSessionManager: UnlockSessionManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var boundaryCheck: Job? = null
    private var currentPackage: String? = null
    private var lastActivityClass: String? = null
    private var lastBlockedKey: String? = null
    private var lastBlockTimeMs: Long = 0L
    private var lastContentScanMs: Long = 0L
    private var lastToastMs: Long = 0L
    private var lastDmRedirectMs: Long = 0L
    private var lastGlobalBackMs: Long = 0L
    private var lastAdSkipClickMs: Long = 0L

    @Volatile
    private var cachedYoutubeAutoSkipAds: Boolean = false

    companion object {
        private const val TAG = "BlockA11yService"
        internal val encounters = com.focusforge.domain.engine.EncounterGate()
        private const val BLOCK_COOLDOWN_MS = 1100L
        private const val CONTENT_SCAN_THROTTLE_MS = 220L
        private const val BACK_MIN_INTERVAL_MS = 1100L

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow

        var isRunning: Boolean
            get() = _isRunningFlow.value
            private set(value) {
                _isRunningFlow.value = value
            }

        private var activeInstance: WeakReference<BlockAccessibilityService>? = null

        // Some foreground apps emit no accessibility events while idle.
        fun recheckAfterPass(pkg: String, minutes: Int) {
            val svc = activeInstance?.get() ?: return
            svc.serviceScope.launch(Dispatchers.Main) {
                delay(minutes.coerceAtLeast(1) * 60_000L + 100L)
                if (activeInstance?.get() !== svc || !svc.isScreenAvailable()) return@launch
                val root = svc.rootInActiveWindow ?: return@launch
                if (root.packageName?.toString() != pkg || pkg == svc.packageName ||
                    pkg in svc.IGNORED_SYSTEM_PACKAGES || BlockRuleEngine.isEmergencyOrDialerPackage(pkg)) return@launch
                svc.scanWindow(pkg, root, System.currentTimeMillis(), allowAdSkip = false)
            }
        }

        fun requestDelayedBack(delayMs: Long = 260L) {
            val svc = activeInstance?.get() ?: return
            svc.mainHandler.postDelayed({ svc.safePerformBack() }, delayMs)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        activeInstance = WeakReference(this)
        serviceScope.launch { detectorRegistry.ensureLoaded() }
        serviceScope.launch {
            preferences.settings.collect { settings ->
                cachedYoutubeAutoSkipAds = settings.youtubeAutoSkipAds
            }
        }
        // Re-evaluate a quiet foreground app when a schedule or daily limit can start.
        // Never poll the screen while locked or scan unrelated apps.
        boundaryCheck?.cancel()
        boundaryCheck = serviceScope.launch {
            combine(blockRuleDao.getEnabledRules(), planDao.getAllPlans()) { rules, plans ->
                rules.asSequence().filter { it.scheduleStart != null ||
                    it.blockType == com.focusforge.domain.model.BlockType.TIME_BUDGET }
                    .map { it.packageName }.toSet() + plans.asSequence()
                    .filter { it.isEnabled && it.startTime != null && it.endTime != null }
                    .flatMap { it.blockedPackages.asSequence() }
            }.distinctUntilChanged().collectLatest { timed ->
                if (timed.isEmpty()) return@collectLatest
                while (isActive) {
                    delay(60_000L - (System.currentTimeMillis() % 60_000L) + 150L)
                    withContext(Dispatchers.Main) {
                        if (!isScreenAvailable()) return@withContext
                        val root = rootInActiveWindow ?: return@withContext
                        val pkg = root.packageName?.toString() ?: return@withContext
                        if (pkg !in timed || pkg == packageName || pkg in IGNORED_SYSTEM_PACKAGES ||
                            BlockRuleEngine.isEmergencyOrDialerPackage(pkg)) return@withContext
                        scanWindow(pkg, root, System.currentTimeMillis(), allowAdSkip = false)
                    }
                }
            }
        }
        Log.d(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return

        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isContentChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED

        if (!isWindowChange && !isContentChange) return

        val root = resolveActiveAppRoot(event) ?: return
        val pkg = root.packageName?.toString() ?: event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in IGNORED_SYSTEM_PACKAGES || BlockRuleEngine.isEmergencyOrDialerPackage(pkg)) {
            return
        }

        if (isWindowChange) {
            event.className?.toString()?.let { lastActivityClass = it }
            if (pkg != currentPackage) currentPackage = pkg
        }

        val now = System.currentTimeMillis()
        // A tab click can arrive immediately after a content event. Never drop that transition.
        if (!isWindowChange && event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            now - lastContentScanMs < CONTENT_SCAN_THROTTLE_MS
        ) return
        lastContentScanMs = now
        scanWindow(pkg, root, now, allowAdSkip = true)
    }

    private fun isScreenAvailable() =
        getSystemService(android.os.PowerManager::class.java).isInteractive &&
            !getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked

    private fun scanWindow(pkg: String, root: AccessibilityNodeInfo, now: Long, allowAdSkip: Boolean) {
        val scan = encounters.snapshot(android.os.SystemClock.elapsedRealtime()) ?: return
        val metrics = resources.displayMetrics
        val (snapshot, skippedAd) = AccessibilityNodeMatcher.captureSnapshot(
            pkg = pkg,
            root = root,
            screenW = metrics.widthPixels.coerceAtLeast(1),
            screenH = metrics.heightPixels.coerceAtLeast(1),
            detectorRegistry = detectorRegistry,
            lastActivityClass = lastActivityClass,
            autoSkipYouTubeAds = allowAdSkip && cachedYoutubeAutoSkipAds,
            nowMs = now,
            lastAdSkipClickMs = lastAdSkipClickMs
        )
        if (skippedAd) lastAdSkipClickMs = now

        serviceScope.launch {
            detectorRegistry.ensureLoaded()
            handleSnapshot(snapshot, scan)
        }
    }

    private fun resolveActiveAppRoot(event: AccessibilityEvent): AccessibilityNodeInfo? {
        val activeAppWindow = windows
            ?.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }
            ?.root
        if (activeAppWindow != null) return activeAppWindow

        val root = rootInActiveWindow
        val rootPkg = root?.packageName?.toString()
        if (rootPkg != null && rootPkg !in IGNORED_SYSTEM_PACKAGES) return root

        val eventPkg = event.packageName?.toString()
        if (eventPkg != null) {
            return windows?.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    it.root?.packageName?.toString() == eventPkg
            }?.root ?: root
        }
        return root
    }

    private suspend fun handleSnapshot(snapshot: WindowSnapshot, scan: Long) {
        if (snapshot.isTargetingFocusForgeSettings && !unlockSessionManager.isAppUnlocked(snapshot.packageName)) {
            val settings = preferences.getSnapshot()
            if (settings.antiTamperGuard) {
                val now = Instant.now()
                val nowMs = System.currentTimeMillis()
                val hasActiveNuclear = blockRuleDao.getEnabledRulesOnce().any {
                    it.isNuclearMode && (it.nuclearExpiresAt == null || now.isBefore(it.nuclearExpiresAt))
                }
                val hasTimedStrictLock = nowMs < settings.strictLockUntilEpochMs
                val hasPersistedTimer = settings.activeTimerPausedRemainingMs == 0L &&
                    settings.activeTimerEndEpochMs > nowMs
                if (FocusTimerService.isRunning || hasPersistedTimer || hasActiveNuclear || hasTimedStrictLock) {
                    val minsLeft = if (hasTimedStrictLock) {
                        ((settings.strictLockUntilEpochMs - nowMs) / 60_000L + 1).coerceAtLeast(1)
                    } else 0L
                    triggerDecision(
                        BlockRuleEngine.BlockDecision(
                            appName = "System Settings",
                            packageName = snapshot.packageName,
                            challenge = if (hasTimedStrictLock) UnlockChallenge.NONE else UnlockChallenge.HOLD,
                            holdDurationSec = 45,
                            isStrict = hasTimedStrictLock,
                            customReason = if (hasTimedStrictLock) {
                                "Timed Strict Lock active (${minsLeft}m left)."
                            } else {
                                "Anti-Tamper Guard: Hold 45s for deliberate emergency access to Settings."
                            }
                        ), scan, count = false
                    )
                    return
                }
            }
        }

        if (!snapshot.browserUrl.isNullOrBlank()) {
            val siteDecision = blockRuleEngine.evaluateBrowserUrl(snapshot.packageName, snapshot.browserUrl)
            if (siteDecision != null) {
                triggerDecision(siteDecision, scan)
                return
            }
        }

        val resolvedLabel = runCatching {
            val info = packageManager.getApplicationInfo(snapshot.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrNull()

        val appDecision = blockRuleEngine.evaluateApp(
            packageName = snapshot.packageName,
            detectedFeatures = snapshot.detectedFeatures,
            visibleTexts = snapshot.visibleTexts,
            isInstagramDmSafeScreen = snapshot.isInstagramDmSafe,
            resolvedAppName = resolvedLabel
        )
        if (appDecision != null) {
            triggerDecision(appDecision, scan)
        }
    }

    private suspend fun triggerDecision(decision: BlockRuleEngine.BlockDecision, scan: Long, count: Boolean = true) {
        val instant = decision.instantBackRedirect && (decision.featureBlocked != null ||
            (decision.blockedSitePattern != null && decision.safeRedirectUrl != null))
        if (!instant) {
            val ticket = encounters.claim(scan, android.os.SystemClock.elapsedRealtime()) ?: return
            var launched = false
            try {
                launched = launchOverlay(decision, ticket)
                if (launched && count) logBlockedAttempt(decision.packageName, decision.appName)
            } catch (failure: android.content.ActivityNotFoundException) {
                Log.w(TAG, "Block screen unavailable", failure)
            } catch (failure: SecurityException) {
                Log.w(TAG, "Block screen permission changed", failure)
            } finally {
                if (!launched) encounters.release(ticket)
            }
            return
        }
        if (encounters.snapshot(android.os.SystemClock.elapsedRealtime()) != scan) return
        val blockKey = "${decision.packageName}:${decision.featureBlocked?.name ?: decision.blockedSitePattern ?: "APP"}"
        // Snapshot handlers can complete concurrently. Claim the cooldown before any I/O.
        synchronized(this) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (blockKey == lastBlockedKey && now - lastBlockTimeMs < BLOCK_COOLDOWN_MS) return
            lastBlockedKey = blockKey
            lastBlockTimeMs = now
        }

        if (decision.instantBackRedirect && decision.blockedSitePattern != null && decision.safeRedirectUrl != null) {
            logBlockedAttempt(decision.packageName, decision.appName)
            unlockSessionManager.suppressBriefly(decision.packageName, 2000L)
            val sent = withContext(Dispatchers.Main) { performInstantSiteRedirect(decision) }
            if (sent) recordRedirect(decision)
            return
        }

        if (decision.instantBackRedirect && decision.featureBlocked != null) {
            if (decision.featureBlocked != FeatureTarget.FEED) {
                logBlockedAttempt(decision.packageName, decision.appName)
            }
            val sent = withContext(Dispatchers.Main) { performInstantFeatureRedirect(decision) }
            if (sent) recordRedirect(decision)
            return
        }


    }

    // Record accepted actions separately. They are not choices, XP, or minutes saved.
    private suspend fun recordRedirect(decision: BlockRuleEngine.BlockDecision) {
        if (decision.blockedSitePattern == null) recordSignal(decision.packageName, decision.featureBlocked?.name, false)
        behaviorDao.insertEvent(com.focusforge.domain.model.BehaviorEvent(
            eventType = com.focusforge.domain.model.BehaviorEventType.AUTO_REDIRECT,
            packageName = decision.packageName,
            appName = if (decision.blockedSitePattern == null) decision.appName else "Browser",
            detail = decision.featureBlocked?.name?.lowercase() ?: "website"
        ))
    }

    private fun performInstantSiteRedirect(decision: BlockRuleEngine.BlockDecision): Boolean {
        val safeUrl = decision.safeRedirectUrl ?: return false
        val navigated = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, safeUrl.toUri()).apply {
                setPackage(decision.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(viewIntent)
            true
        }.getOrDefault(false)

        if (navigated) {
            showToast("Blocked ${decision.appName} - returned to safe page")
        }
        return navigated || safePerformBack()
    }

    private fun performInstantFeatureRedirect(decision: BlockRuleEngine.BlockDecision): Boolean {
        val root = rootInActiveWindow ?: return false
        // The user may have switched apps during the asynchronous rule lookup.
        if (root.packageName?.toString() != decision.packageName) return false
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val now = System.currentTimeMillis()

        if (decision.redirectToInstagramDm) {
            if (now - lastDmRedirectMs > 1200L && AccessibilityNodeMatcher.tryClickInstagramInbox(root, screenW, screenH)) {
                lastDmRedirectMs = now
                if (decision.featureBlocked != FeatureTarget.FEED) {
                    showToast("Blocked ${decision.featureBlocked?.name?.lowercase()} - opening DMs")
                }
                return true
            }
            if (decision.featureBlocked == FeatureTarget.FEED) return false
        }

        if (decision.packageName == "com.google.android.youtube" &&
            AccessibilityNodeMatcher.tryClickYouTubeHome(root, screenW, screenH)
        ) {
            showToast("Blocked by FocusForge")
            return true
        }

        if (decision.featureBlocked != FeatureTarget.FEED || decision.packageName != "com.instagram.android") {
            if (safePerformBack()) {
                val label = decision.featureBlocked?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Feature"
                showToast("$label blocked by FocusForge")
                return true
            }
        }
        return false
    }

    private fun safePerformBack(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastGlobalBackMs < BACK_MIN_INTERVAL_MS) return false
        lastGlobalBackMs = now
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun showToast(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastMs > 2000L) {
            lastToastMs = now
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun launchOverlay(decision: BlockRuleEngine.BlockDecision, ticket: Long): Boolean {
        val grayscaleCue = runCatching { preferences.getSnapshot().grayscaleOverlayCue }.getOrDefault(true)
        return withContext(Dispatchers.Main) {
            if (!isScreenAvailable()) return@withContext false
            val foreground = rootInActiveWindow?.packageName?.toString()
            if (foreground != null && foreground != decision.packageName && foreground !in IGNORED_SYSTEM_PACKAGES)
                return@withContext false
            val intent = Intent(this@BlockAccessibilityService, BlockOverlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("encounter", ticket)
                putExtra("package_name", decision.packageName)
                putExtra("app_name", decision.appName)
                putExtra("challenge_type", decision.challenge.name)
                putExtra("hold_duration", decision.holdDurationSec)
                putExtra("target_steps", decision.targetSteps)
                putExtra("math_operation", decision.mathOperation.name)
                putExtra("math_difficulty", decision.mathDifficulty.name)
                putExtra("custom_sentence", decision.customSentence)
                putExtra("feature_blocked", decision.featureBlocked?.name)
                putExtra("blocked_site", decision.blockedSitePattern)
                putExtra("safe_redirect_url", decision.safeRedirectUrl)
                putExtra("is_sub_path_site", decision.isSubPathSite)
                putExtra("is_nuclear", decision.isNuclear)
                putExtra("is_strict", decision.isStrict)
                putExtra("is_bedtime", decision.isBedtime)
                putExtra("is_focus_lock", decision.isFocusLock)
                putExtra("custom_reason", decision.customReason)
                putExtra("grayscale_cue", grayscaleCue)
            }
            startActivity(intent)
            true
        }
    }

    private suspend fun logBlockedAttempt(packageName: String, appName: String) {
        usageLogDao.recordBlock(packageName, appName, LocalDate.now())
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        activeInstance = null
        serviceScope.cancel()
        Log.d(TAG, "Accessibility service destroyed")
    }

    private val IGNORED_SYSTEM_PACKAGES = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )
}
