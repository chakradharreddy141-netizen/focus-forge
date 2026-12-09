package com.focusforge.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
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
import com.focusforge.domain.model.UsageLog
import com.focusforge.ui.overlay.BlockOverlayActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.lang.ref.WeakReference
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/**
 * Accessibility monitor modeled after open-source Android blockers (Scrolless / Curbox):
 * - Checks node.isVisibleToUser + on-screen bounds (rejects off-screen ViewPager tabs/caches)
 * - Uses size thresholds for full-screen video viewers (YouTube reel_recycler >= 70% screen,
 *   Instagram reel_viewer_root >= 60% screen, Facebook structural RecyclerView->Button->SurfaceView)
 * - Prevents Instagram DMs-Only from ever firing Back on Home/root screen so it never exits the app
 * - Rate-limits GLOBAL_ACTION_BACK so double-back never closes the foreground app
 */
@AndroidEntryPoint
class BlockAccessibilityService : AccessibilityService() {

    @Inject lateinit var blockRuleEngine: BlockRuleEngine
    @Inject lateinit var blockRuleDao: BlockRuleDao
    @Inject lateinit var usageLogDao: UsageLogDao
    @Inject lateinit var detectorRegistry: ContentDetectorRegistry
    @Inject lateinit var preferences: FocusForgePreferences
    @Inject lateinit var unlockSessionManager: UnlockSessionManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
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

    private data class WindowSnapshot(
        val packageName: String,
        val detectedFeatures: Set<FeatureTarget>,
        val browserUrl: String?,
        val visibleTexts: List<String>,
        val isInstagramDmSafe: Boolean,
        val isInstagramDmVideoReply: Boolean,
        val isTargetingFocusForgeSettings: Boolean
    )

    companion object {
        private const val TAG = "BlockA11yService"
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

        fun requestDelayedBack(delayMs: Long = 260L) {
            val svc = activeInstance?.get() ?: return
            svc.mainHandler.postDelayed({
                svc.safePerformBack()
            }, delayMs)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
        activeInstance = WeakReference(this)
        serviceScope.launch {
            detectorRegistry.ensureLoaded()
        }
        serviceScope.launch {
            preferences.settings.collect { settings ->
                cachedYoutubeAutoSkipAds = settings.youtubeAutoSkipAds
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
        if (pkg == packageName) return

        if (isWindowChange) {
            event.className?.toString()?.let { lastActivityClass = it }
            if (pkg != currentPackage) {
                currentPackage = pkg
            }
        }

        val now = System.currentTimeMillis()
        if (!isWindowChange && now - lastContentScanMs < CONTENT_SCAN_THROTTLE_MS) {
            return
        }
        lastContentScanMs = now

        val snapshot = captureSnapshot(pkg, root)

        serviceScope.launch {
            detectorRegistry.ensureLoaded()
            handleSnapshot(snapshot)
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

    private fun captureSnapshot(pkg: String, root: AccessibilityNodeInfo): WindowSnapshot {
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)

        val isIgDmVideoReply = if (pkg == "com.instagram.android") {
            hasVisibleViewId(root, "com.instagram.android:id/reply_bar_container_scroll_view", screenW, screenH) ||
                (hasVisibleViewId(root, "com.instagram.android:id/reply_bar_edittext", screenW, screenH) &&
                    !hasVisibleViewId(root, "com.instagram.android:id/suggested_title", screenW, screenH))
        } else false

        val isIgDmSafe = if (pkg == "com.instagram.android") {
            isInsideInstagramDms(root, screenW, screenH) || isIgDmVideoReply
        } else false

        val detectedFeatures = mutableSetOf<FeatureTarget>()
        if (detectorRegistry.isSupportedApp(pkg)) {
            for (detector in detectorRegistry.getDetectors(pkg)) {
                if (isIgDmSafe && (detector.feature == FeatureTarget.EXPLORE || detector.feature == FeatureTarget.FEED)) {
                    continue
                }
                if (matchesDetector(pkg, root, detector, screenW, screenH)) {
                    detectedFeatures.add(detector.feature)
                }
            }
        }

        // Structural & ActivityName fallbacks from Scrolless for Facebook, Instagram & YouTube
        if (pkg == "com.facebook.katana") {
            if (hasFacebookReelsStructuralMatch(root, screenW, screenH) ||
                hasSelectedContentDescPrefix(root, "Reels", screenW, screenH)
            ) {
                detectedFeatures.add(FeatureTarget.REELS)
            }
            if (lastActivityClass?.contains("StoryViewerActivity", ignoreCase = true) == true) {
                detectedFeatures.add(FeatureTarget.STORIES)
            }
        }

        if (pkg == "com.instagram.android" &&
            !isIgDmSafe &&
            hasVisibleViewId(root, "com.instagram.android:id/clips_viewer_view_pager", screenW, screenH)
        ) {
            detectedFeatures.add(FeatureTarget.REELS)
        }

        // WallHabit-style YouTube Auto-Skip Ads using live window hierarchy before node detaches
        if (pkg == "com.google.android.youtube" && cachedYoutubeAutoSkipAds) {
            trySkipYouTubeAd(root, screenW, screenH)
        }

        var browserUrl: String? = null
        if (detectorRegistry.isSupportedBrowser(pkg)) {
            for (urlId in detectorRegistry.getBrowserUrlBarIds(pkg)) {
                val nodes = root.findAccessibilityNodeInfosByViewId(urlId)
                val firstText = nodes?.firstOrNull { isOnScreen(it, screenW, screenH) }?.text?.toString()
                if (!firstText.isNullOrBlank()) {
                    browserUrl = firstText
                    break
                }
            }
        }

        val visibleTexts = mutableListOf<String>()
        if (pkg == "com.google.android.youtube" || isSettingsPackage(pkg)) {
            collectVisibleTexts(root, visibleTexts, maxCount = 30)
        }

        val targetingSelf = isSettingsPackage(pkg) &&
            visibleTexts.any { it.contains("FocusForge", ignoreCase = true) } &&
            visibleTexts.any {
                it.contains("Force stop", ignoreCase = true) ||
                    it.contains("Uninstall", ignoreCase = true) ||
                    it.contains("Accessibility", ignoreCase = true) ||
                    it.contains("Deactivate", ignoreCase = true)
            }

        return WindowSnapshot(
            packageName = pkg,
            detectedFeatures = detectedFeatures,
            browserUrl = browserUrl,
            visibleTexts = visibleTexts,
            isInstagramDmSafe = isIgDmSafe,
            isInstagramDmVideoReply = isIgDmVideoReply,
            isTargetingFocusForgeSettings = targetingSelf
        )
    }

    private fun isInsideInstagramDms(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val dmIds = listOf(
            "com.instagram.android:id/direct_inbox_list",
            "com.instagram.android:id/direct_thread_recycler_view",
            "com.instagram.android:id/row_thread_composer_edittext",
            "com.instagram.android:id/direct_inbox_search",
            "com.instagram.android:id/inbox_refreshable_thread_list_recyclerview"
        )
        if (dmIds.any { hasVisibleViewId(root, it, screenW, screenH) }) {
            return true
        }
        if (hasVisibleSelectedViewId(root, "com.instagram.android:id/direct_inbox_tab", screenW, screenH) ||
            hasVisibleSelectedViewId(root, "com.instagram.android:id/direct_tab", screenW, screenH)
        ) {
            return true
        }
        val dmMarkers = listOf("Primary", "General", "Requests", "Message...", "Ask Meta AI or search", "Your note")
        return dmMarkers.any { marker -> treeHasVisibleExactText(root, marker, screenW, screenH, depth = 0) }
    }

    private suspend fun handleSnapshot(snapshot: WindowSnapshot) {
        if (snapshot.isTargetingFocusForgeSettings) {
            val settings = preferences.getSnapshot()
            if (settings.antiTamperGuard) {
                val now = Instant.now()
                val hasActiveNuclear = blockRuleDao.getEnabledRulesOnce().any {
                    it.isNuclearMode && (it.nuclearExpiresAt == null || now.isBefore(it.nuclearExpiresAt))
                }
                val hasStrictLock = System.currentTimeMillis() < settings.strictLockUntilEpochMs
                if (FocusTimerService.isRunning || hasActiveNuclear || hasStrictLock) {
                    launchOverlay(
                        BlockRuleEngine.BlockDecision(
                            appName = "System Settings",
                            packageName = snapshot.packageName,
                            challenge = com.focusforge.domain.model.UnlockChallenge.NONE,
                            isStrict = true,
                            customReason = "Anti-Tamper Guard: Strict/Nuclear or Focus Session is active."
                        )
                    )
                    return
                }
            }
        }

        if (!snapshot.browserUrl.isNullOrBlank()) {
            val siteDecision = blockRuleEngine.evaluateBrowserUrl(snapshot.packageName, snapshot.browserUrl)
            if (siteDecision != null) {
                triggerDecision(siteDecision)
                return
            }
        }

        val resolvedLabel = runCatching {
            val info = packageManager.getApplicationInfo(snapshot.packageName, 0)
            packageManager.getApplicationLabel(info)?.toString()
        }.getOrNull()

        val appDecision = blockRuleEngine.evaluateApp(
            packageName = snapshot.packageName,
            detectedFeatures = snapshot.detectedFeatures,
            visibleTexts = snapshot.visibleTexts,
            isInstagramDmSafeScreen = snapshot.isInstagramDmSafe,
            resolvedAppName = resolvedLabel
        )
        if (appDecision != null) {
            triggerDecision(appDecision)
        }
    }

    private suspend fun triggerDecision(decision: BlockRuleEngine.BlockDecision) {
        val blockKey = "${decision.packageName}:${decision.featureBlocked?.name ?: decision.blockedSitePattern ?: "APP"}"
        val now = System.currentTimeMillis()
        if (blockKey == lastBlockedKey && now - lastBlockTimeMs < BLOCK_COOLDOWN_MS) return

        lastBlockedKey = blockKey
        lastBlockTimeMs = now

        if (decision.instantBackRedirect && decision.featureBlocked != null) {
            if (decision.featureBlocked != FeatureTarget.FEED) {
                logBlockedAttempt(decision.packageName, decision.appName)
            }
            withContext(Dispatchers.Main) {
                performInstantFeatureRedirect(decision)
            }
            return
        }

        logBlockedAttempt(decision.packageName, decision.appName)
        launchOverlay(decision)
    }

    private fun performInstantFeatureRedirect(decision: BlockRuleEngine.BlockDecision) {
        val root = rootInActiveWindow
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels.coerceAtLeast(1)
        val screenH = metrics.heightPixels.coerceAtLeast(1)
        val now = System.currentTimeMillis()

        // Instagram DMs-Only: click Inbox/Direct tab/button safely, NEVER press Back from Home root!
        if (decision.redirectToInstagramDm && root != null) {
            if (now - lastDmRedirectMs > 1200L) {
                if (tryClickInstagramInbox(root, screenW, screenH)) {
                    lastDmRedirectMs = now
                    if (decision.featureBlocked != FeatureTarget.FEED) {
                        showToast("Blocked ${decision.featureBlocked?.name?.lowercase()} - opening DMs")
                    }
                    return
                }
            }
            if (decision.featureBlocked == FeatureTarget.FEED) {
                // Never press Back from Home Feed because Back on Instagram root closes the app!
                return
            }
        }

        // For YouTube Shorts / Explore: prefer clicking the Home tab so we stay inside YouTube
        if (decision.packageName == "com.google.android.youtube" && root != null) {
            if (tryClickYouTubeHome(root, screenW, screenH)) {
                showToast("Blocked by FocusForge")
                return
            }
        }

        // For non-Home sub-views (Reels, Shorts player, Stories, Explore, Spotlight): safe Back
        if (decision.featureBlocked != FeatureTarget.FEED || decision.packageName != "com.instagram.android") {
            if (safePerformBack()) {
                val label = decision.featureBlocked?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Feature"
                showToast("$label blocked by FocusForge")
            }
        }
    }

    private fun safePerformBack(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastGlobalBackMs < BACK_MIN_INTERVAL_MS) return false
        lastGlobalBackMs = now
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun tryClickInstagramInbox(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val inboxIds = listOf(
            "com.instagram.android:id/action_bar_inbox_button",
            "com.instagram.android:id/direct_tab",
            "com.instagram.android:id/direct_inbox_tab"
        )
        for (id in inboxIds) {
            val target = root.findAccessibilityNodeInfosByViewId(id)
                ?.firstOrNull { isOnScreen(it, screenW, screenH) }
            if (target != null && clickNodeOrParent(target)) return true
        }
        val descHints = listOf("Direct", "Messenger", "No unread messages", "unread message", "Messages", "Chats")
        for (hint in descHints) {
            val found = findVisibleNodeByDescContains(root, hint, screenW, screenH, depth = 0)
            if (found != null && clickNodeOrParent(found)) return true
        }
        return false
    }

    private fun tryClickYouTubeHome(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val homeTarget = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/pivot_bar_tab_home")
            ?.firstOrNull { isOnScreen(it, screenW, screenH) }
        if (homeTarget != null && !isNodeOrParentSelected(homeTarget) && clickNodeOrParent(homeTarget)) {
            return true
        }
        val homeDesc = findVisibleNodeByDescEquals(root, "Home", screenW, screenH, depth = 0)
        return homeDesc != null && !isNodeOrParentSelected(homeDesc) && clickNodeOrParent(homeDesc)
    }

    /**
     * Automatically taps YouTube's "Skip" / "Skip Ad" button once the countdown finishes
     * and the skip button becomes interactive inside the video player overlay.
     */
    private fun trySkipYouTubeAd(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastAdSkipClickMs < 1200L) return false

        val skipIds = listOf(
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/modern_skip_ad_button",
            "com.google.android.youtube:id/skip_ad_button_container",
            "com.google.android.youtube:id/skip_ad_button_text"
        )
        for (id in skipIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id) ?: continue
            for (node in nodes) {
                if (!isOnScreen(node, screenW, screenH)) continue
                val txt = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                // Skip countdown still running if it only shows digits like "5" or "Skip in 3"
                val hasCountdownDigits = txt.any { it.isDigit() } || desc.contains("in ", ignoreCase = true)
                if (!hasCountdownDigits && clickNodeOrParent(node)) {
                    lastAdSkipClickMs = now
                    return true
                }
            }
        }

        val fallback = findYouTubeSkipTextNode(root, screenW, screenH, depth = 0)
        if (fallback != null && clickNodeOrParent(fallback)) {
            lastAdSkipClickMs = now
            return true
        }
        return false
    }

    private fun findYouTubeSkipTextNode(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (depth > 16) return null
        if (isOnScreen(node, screenW, screenH)) {
            val txt = node.text?.toString()?.trim()?.lowercase()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase()
            val isSkipLabel = txt in SKIP_AD_LABELS || desc in SKIP_AD_LABELS
            if (isSkipLabel) {
                val r = rectOf(node)
                val maxBottom = if (screenH >= screenW) screenH * 0.54f else screenH * 0.96f
                val fitsPlayerOverlay = r.width() <= screenW * 0.48f &&
                    r.height() <= screenH * 0.14f &&
                    r.left >= screenW * 0.42f &&
                    r.bottom <= maxBottom
                if (fitsPlayerOverlay) return node
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findYouTubeSkipTextNode(child, screenW, screenH, depth + 1)
            if (match != null) return match
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 4) {
            if (cur.isClickable && cur.isEnabled) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            hops++
        }
        return false
    }

    private fun showToast(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastMs > 2000L) {
            lastToastMs = now
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun launchOverlay(decision: BlockRuleEngine.BlockDecision) {
        val grayscaleCue = runCatching { preferences.getSnapshot().grayscaleOverlayCue }.getOrDefault(true)

        withContext(Dispatchers.Main) {
            val intent = Intent(this@BlockAccessibilityService, BlockOverlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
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
                putExtra("is_nuclear", decision.isNuclear)
                putExtra("is_strict", decision.isStrict)
                putExtra("is_bedtime", decision.isBedtime)
                putExtra("is_focus_lock", decision.isFocusLock)
                putExtra("custom_reason", decision.customReason)
                putExtra("grayscale_cue", grayscaleCue)
            }
            startActivity(intent)
        }
    }

    private fun matchesDetector(
        pkg: String,
        root: AccessibilityNodeInfo,
        detector: ContentDetectorRegistry.DetectorRule,
        screenW: Int,
        screenH: Int
    ): Boolean {
        for (resId in detector.resourceIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(resId)
                ?.filter { isOnScreen(it, screenW, screenH) }
                ?: continue
            if (nodes.isEmpty()) continue

            val isNavTab = resId.endsWith("_tab") || resId.contains("pivot_bar_tab")
            if (isNavTab) {
                if (nodes.any { isNodeOrParentSelected(it) }) return true
                continue
            }

            // YouTube reel_recycler appears in short height on Home feed; full-screen Shorts player is >= 65% height
            if (resId == "com.google.android.youtube:id/reel_recycler") {
                if (nodes.any { rectOf(it).height() >= screenH * 0.65f }) return true
                continue
            }

            // Instagram Stories / Viewer must fill at least 55% of screen height
            if (detector.feature == FeatureTarget.STORIES && pkg == "com.instagram.android") {
                if (nodes.any { rectOf(it).height() >= screenH * 0.55f }) return true
                continue
            }

            // YouTube Study Mode: only inspect when expanded video player is visible (>= 20% screen height)
            // so the collapsed mini-player or search screen never blocks searching for lectures
            if (detector.feature == FeatureTarget.RECOMMENDATIONS && pkg == "com.google.android.youtube") {
                if (nodes.any { rectOf(it).height() >= screenH * 0.20f }) return true
                continue
            }

            // YouTube engagement panel: trigger COMMENTS only when Comments header/input is visible inside
            if (detector.feature == FeatureTarget.COMMENTS && pkg == "com.google.android.youtube") {
                val hasCommentMarker = treeHasVisibleExactText(root, "Comments", screenW, screenH, depth = 0) ||
                    treeHasVisibleExactText(root, "Add a comment...", screenW, screenH, depth = 0)
                if (hasCommentMarker) return true
                continue
            }

            return true
        }

        if (detector.contentDescriptions.isNotEmpty() &&
            treeContainsVisibleSelectedDesc(root, detector.contentDescriptions, screenW, screenH, depth = 0)
        ) {
            return true
        }

        if (detector.textPatterns.isNotEmpty() &&
            treeContainsVisibleSelectedText(root, detector.textPatterns, screenW, screenH, depth = 0)
        ) {
            return true
        }

        return false
    }

    /**
     * Scrolless structural detector for Facebook Reels:
     * visible scrollable RecyclerView (>= 90% width, >= 75% height) -> long-clickable Button -> SurfaceView
     */
    private fun hasFacebookReelsStructuralMatch(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): Boolean {
        return findMatchingNode(root, depth = 0) { node ->
            isOnScreen(node, screenW, screenH) &&
                node.isScrollable &&
                node.className?.toString() == "androidx.recyclerview.widget.RecyclerView" &&
                rectOf(node).width() >= screenW * 0.9f &&
                rectOf(node).height() >= screenH * 0.75f &&
                hasDescendantMatch(node, depth = 0) { btn ->
                    isOnScreen(btn, screenW, screenH) &&
                        btn.isLongClickable &&
                        btn.className?.toString() == "android.widget.Button" &&
                        rectOf(btn).height() >= screenH * 0.7f &&
                        hasDescendantMatch(btn, depth = 0) { surf ->
                            isOnScreen(surf, screenW, screenH) &&
                                surf.className?.toString() == "android.view.SurfaceView" &&
                                rectOf(surf).height() >= screenH * 0.7f
                        }
                }
        }
    }

    private fun hasSelectedContentDescPrefix(
        root: AccessibilityNodeInfo,
        prefix: String,
        screenW: Int,
        screenH: Int
    ): Boolean {
        return findMatchingNode(root, depth = 0) { node ->
            isOnScreen(node, screenW, screenH) &&
                isNodeOrParentSelected(node) &&
                node.contentDescription?.toString()?.startsWith(prefix, ignoreCase = true) == true
        }
    }

    private fun findMatchingNode(
        node: AccessibilityNodeInfo,
        depth: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        if (depth > 14) return false
        if (predicate(node)) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findMatchingNode(child, depth + 1, predicate)) return true
        }
        return false
    }

    private fun hasDescendantMatch(
        node: AccessibilityNodeInfo,
        depth: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        if (depth > 8) return false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (predicate(child) || hasDescendantMatch(child, depth + 1, predicate)) return true
        }
        return false
    }

    private fun hasVisibleViewId(root: AccessibilityNodeInfo, resId: String, screenW: Int, screenH: Int): Boolean {
        return root.findAccessibilityNodeInfosByViewId(resId)
            ?.any { isOnScreen(it, screenW, screenH) } == true
    }

    private fun hasVisibleSelectedViewId(root: AccessibilityNodeInfo, resId: String, screenW: Int, screenH: Int): Boolean {
        return root.findAccessibilityNodeInfosByViewId(resId)
            ?.any { isOnScreen(it, screenW, screenH) && isNodeOrParentSelected(it) } == true
    }

    private fun rectOf(node: AccessibilityNodeInfo): Rect {
        val r = Rect()
        node.getBoundsInScreen(r)
        return r
    }

    private fun isOnScreen(node: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        if (!node.isVisibleToUser) return false
        val r = rectOf(node)
        return r.width() > 0 && r.height() > 0 &&
            r.right > 0 && r.left < screenW &&
            r.bottom > 0 && r.top < screenH
    }

    private fun isNodeOrParentSelected(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        repeat(4) {
            if (cur == null) return false
            if (cur.isSelected) return true
            cur = cur.parent
        }
        return false
    }

    private fun treeContainsVisibleSelectedDesc(
        node: AccessibilityNodeInfo,
        targets: List<String>,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): Boolean {
        if (depth > 14) return false
        val desc = node.contentDescription?.toString()
        if (!desc.isNullOrBlank() &&
            isOnScreen(node, screenW, screenH) &&
            isNodeOrParentSelected(node) &&
            targets.any { desc.equals(it, ignoreCase = true) || desc.startsWith("$it,", ignoreCase = true) }
        ) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (treeContainsVisibleSelectedDesc(child, targets, screenW, screenH, depth + 1)) return true
        }
        return false
    }

    private fun treeContainsVisibleSelectedText(
        node: AccessibilityNodeInfo,
        targets: List<String>,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): Boolean {
        if (depth > 14) return false
        val text = node.text?.toString()
        if (!text.isNullOrBlank() &&
            isOnScreen(node, screenW, screenH) &&
            isNodeOrParentSelected(node) &&
            targets.any { text.equals(it, ignoreCase = true) }
        ) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (treeContainsVisibleSelectedText(child, targets, screenW, screenH, depth + 1)) return true
        }
        return false
    }

    private fun treeHasVisibleExactText(
        node: AccessibilityNodeInfo,
        target: String,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): Boolean {
        if (depth > 12) return false
        val text = node.text?.toString()
        if (text != null && isOnScreen(node, screenW, screenH) && text.equals(target, ignoreCase = true)) {
            return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (treeHasVisibleExactText(child, target, screenW, screenH, depth + 1)) return true
        }
        return false
    }

    private fun findVisibleNodeByDescContains(
        node: AccessibilityNodeInfo,
        hint: String,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (depth > 12) return null
        val desc = node.contentDescription?.toString()
        if (desc != null && isOnScreen(node, screenW, screenH) && desc.contains(hint, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findVisibleNodeByDescContains(child, hint, screenW, screenH, depth + 1)
            if (match != null) return match
        }
        return null
    }

    private fun findVisibleNodeByDescEquals(
        node: AccessibilityNodeInfo,
        target: String,
        screenW: Int,
        screenH: Int,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (depth > 12) return null
        val desc = node.contentDescription?.toString()
        if (desc != null && isOnScreen(node, screenW, screenH) && desc.equals(target, ignoreCase = true)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findVisibleNodeByDescEquals(child, target, screenW, screenH, depth + 1)
            if (match != null) return match
        }
        return null
    }

    private fun collectVisibleTexts(
        node: AccessibilityNodeInfo,
        out: MutableList<String>,
        maxCount: Int,
        depth: Int = 0
    ) {
        if (out.size >= maxCount || depth > 14) return
        if (node.isVisibleToUser) {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxCount) break
            val child = node.getChild(i) ?: continue
            collectVisibleTexts(child, out, maxCount, depth + 1)
        }
    }

    private fun isSettingsPackage(pkg: String): Boolean =
        pkg == "com.android.settings" ||
            pkg == "com.google.android.packageinstaller" ||
            pkg == "com.android.packageinstaller" ||
            pkg == "com.oplus.appdetail"

    private suspend fun logBlockedAttempt(packageName: String, appName: String) {
        val today = LocalDate.now()
        val existing = usageLogDao.getLogForAppOnDate(packageName, today)
        if (existing != null) {
            usageLogDao.updateLog(existing.copy(blockedCount = existing.blockedCount + 1))
        } else {
            usageLogDao.insertLog(
                UsageLog(
                    packageName = packageName,
                    appName = appName,
                    date = today,
                    blockedCount = 1
                )
            )
        }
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

    private val SKIP_AD_LABELS = setOf("skip", "skip ad", "skip ads")

    private val IGNORED_SYSTEM_PACKAGES = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )
}
