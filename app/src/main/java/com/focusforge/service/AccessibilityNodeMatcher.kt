package com.focusforge.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.focusforge.data.detectors.ContentDetectorRegistry
import com.focusforge.domain.model.FeatureTarget

data class WindowSnapshot(
    val packageName: String,
    val detectedFeatures: Set<FeatureTarget>,
    val browserUrl: String?,
    val visibleTexts: List<String>,
    val isInstagramDmSafe: Boolean,
    val isInstagramDmVideoReply: Boolean,
    val isTargetingFocusForgeSettings: Boolean
)

/**
 * Stateless AccessibilityNodeInfo traversal and view-hierarchy matching utilities.
 * Keeps BlockAccessibilityService lean and separates node scanning from coroutine rule logic.
 */
object AccessibilityNodeMatcher {

    private val SKIP_AD_LABELS = setOf("skip", "skip ad", "skip ads")

    private val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.oplus.appdetail"
    )

    fun isSettingsPackage(pkg: String): Boolean = pkg in SETTINGS_PACKAGES

    fun captureSnapshot(
        pkg: String,
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        detectorRegistry: ContentDetectorRegistry,
        lastActivityClass: String?,
        autoSkipYouTubeAds: Boolean,
        nowMs: Long,
        lastAdSkipClickMs: Long
    ): Pair<WindowSnapshot, Boolean> {
        val isIgDmVideoReply = if (pkg == "com.instagram.android") {
            hasVisibleViewId(root, "com.instagram.android:id/reply_bar_container_scroll_view", screenW, screenH) ||
                (hasVisibleViewId(root, "com.instagram.android:id/reply_bar_edittext", screenW, screenH) &&
                    !hasVisibleViewId(root, "com.instagram.android:id/suggested_title", screenW, screenH))
        } else false

        val isIgDmSafe = if (pkg == "com.instagram.android") {
            isInsideInstagramDms(root, screenW, screenH) || isIgDmVideoReply
        } else false

        val isYouTubeSearching = pkg == "com.google.android.youtube" &&
            hasVisibleViewId(root, "com.google.android.youtube:id/search_edit_text", screenW, screenH)

        val detectedFeatures = mutableSetOf<FeatureTarget>()
        if (detectorRegistry.isSupportedApp(pkg)) {
            for (detector in detectorRegistry.getDetectors(pkg)) {
                if (isIgDmSafe && (detector.feature == FeatureTarget.EXPLORE || detector.feature == FeatureTarget.FEED)) {
                    continue
                }
                if (isYouTubeSearching && detector.feature == FeatureTarget.RECOMMENDATIONS) {
                    continue
                }
                if (matchesDetector(pkg, root, detector, screenW, screenH)) {
                    detectedFeatures.add(detector.feature)
                }
            }
        }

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

        var adSkipped = false
        if (pkg == "com.google.android.youtube" && autoSkipYouTubeAds && nowMs - lastAdSkipClickMs >= 1200L) {
            adSkipped = trySkipYouTubeAd(root, screenW, screenH)
        }

        var browserUrl: String? = null
        if (detectorRegistry.isSupportedBrowser(pkg)) {
            for (urlId in detectorRegistry.getBrowserUrlBarIds(pkg)) {
                val nodes = root.findAccessibilityNodeInfosByViewId(urlId)
                val firstNode = nodes?.firstOrNull { isOnScreen(it, screenW, screenH) }
                // Wait while user is actively typing/editing inside the browser address bar
                if (firstNode != null && !firstNode.isFocused) {
                    val firstText = firstNode.text?.toString()
                    if (!firstText.isNullOrBlank()) {
                        browserUrl = firstText
                        break
                    }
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

        val snapshot = WindowSnapshot(
            packageName = pkg,
            detectedFeatures = detectedFeatures,
            browserUrl = browserUrl,
            visibleTexts = visibleTexts,
            isInstagramDmSafe = isIgDmSafe,
            isInstagramDmVideoReply = isIgDmVideoReply,
            isTargetingFocusForgeSettings = targetingSelf
        )
        return snapshot to adSkipped
    }

    fun tryClickInstagramInbox(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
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

    fun tryClickYouTubeHome(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val homeTarget = root.findAccessibilityNodeInfosByViewId("com.google.android.youtube:id/pivot_bar_tab_home")
            ?.firstOrNull { isOnScreen(it, screenW, screenH) }
        if (homeTarget != null && !isNodeOrParentSelected(homeTarget) && clickNodeOrParent(homeTarget)) {
            return true
        }
        val homeDesc = findVisibleNodeByDescEquals(root, "Home", screenW, screenH, depth = 0)
        return homeDesc != null && !isNodeOrParentSelected(homeDesc) && clickNodeOrParent(homeDesc)
    }

    private fun isInsideInstagramDms(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
        val dmIds = listOf(
            "com.instagram.android:id/direct_inbox_list",
            "com.instagram.android:id/direct_thread_recycler_view",
            "com.instagram.android:id/row_thread_composer_edittext",
            "com.instagram.android:id/direct_inbox_search",
            "com.instagram.android:id/inbox_refreshable_thread_list_recyclerview"
        )
        if (dmIds.any { hasVisibleViewId(root, it, screenW, screenH) }) return true
        if (hasVisibleSelectedViewId(root, "com.instagram.android:id/direct_inbox_tab", screenW, screenH) ||
            hasVisibleSelectedViewId(root, "com.instagram.android:id/direct_tab", screenW, screenH)
        ) return true
        val dmMarkers = listOf("Primary", "General", "Requests", "Message...", "Ask Meta AI or search", "Your note")
        return dmMarkers.any { marker -> treeHasVisibleExactText(root, marker, screenW, screenH, depth = 0) }
    }

    private fun trySkipYouTubeAd(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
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
                val hasCountdownDigits = txt.any { it.isDigit() } || desc.contains("in ", ignoreCase = true)
                if (!hasCountdownDigits && clickNodeOrParent(node)) return true
            }
        }
        val fallback = findYouTubeSkipTextNode(root, screenW, screenH, depth = 0)
        return fallback != null && clickNodeOrParent(fallback)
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
            if (txt in SKIP_AD_LABELS || desc in SKIP_AD_LABELS) {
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

            if (detector.feature == FeatureTarget.SHORTS && pkg == "com.google.android.youtube" &&
                resId in SHORTS_VIEW_IDS
            ) {
                if (nodes.any {
                        val rect = rectOf(it)
                        matchesShortsView(
                            resId, rect.top, rect.bottom, screenH,
                            resId.endsWith("tab_shorts") && isNodeOrParentSelected(it)
                        )
                    }
                ) return true
                continue
            }
            val isNavTab = resId.endsWith("_tab") || resId.contains("pivot_bar_tab")
            if (isNavTab) {
                if (nodes.any { isNodeOrParentSelected(it) }) return true
                continue
            }
            if (detector.feature == FeatureTarget.STORIES && pkg == "com.instagram.android") {
                if (nodes.any { rectOf(it).height() >= screenH * 0.55f }) return true
                continue
            }
            if (detector.feature == FeatureTarget.RECOMMENDATIONS && pkg == "com.google.android.youtube") {
                if (nodes.any { rectOf(it).height() >= screenH * 0.20f }) return true
                continue
            }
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
        ) return true

        if (detector.textPatterns.isNotEmpty() &&
            treeContainsVisibleSelectedText(root, detector.textPatterns, screenW, screenH, depth = 0)
        ) return true

        return false
    }

    private fun hasFacebookReelsStructuralMatch(root: AccessibilityNodeInfo, screenW: Int, screenH: Int): Boolean {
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
                                rectOf(surf).height() >= screenH * 0.6f
                        }
                }
        }
    }

    private fun hasSelectedContentDescPrefix(root: AccessibilityNodeInfo, prefix: String, screenW: Int, screenH: Int): Boolean =
        findMatchingNode(root, depth = 0) { node ->
            isOnScreen(node, screenW, screenH) &&
                isNodeOrParentSelected(node) &&
                node.contentDescription?.toString()?.startsWith(prefix, ignoreCase = true) == true
        }

    private fun findMatchingNode(node: AccessibilityNodeInfo, depth: Int, predicate: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (depth > 14) return false
        if (predicate(node)) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (findMatchingNode(child, depth + 1, predicate)) return true
        }
        return false
    }

    private fun hasDescendantMatch(node: AccessibilityNodeInfo, depth: Int, predicate: (AccessibilityNodeInfo) -> Boolean): Boolean {
        if (depth > 8) return false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (predicate(child) || hasDescendantMatch(child, depth + 1, predicate)) return true
        }
        return false
    }

    private fun hasVisibleViewId(root: AccessibilityNodeInfo, resId: String, screenW: Int, screenH: Int): Boolean =
        root.findAccessibilityNodeInfosByViewId(resId)?.any { isOnScreen(it, screenW, screenH) } == true

    private fun hasVisibleSelectedViewId(root: AccessibilityNodeInfo, resId: String, screenW: Int, screenH: Int): Boolean =
        root.findAccessibilityNodeInfosByViewId(resId)?.any { isOnScreen(it, screenW, screenH) && isNodeOrParentSelected(it) } == true

    private fun rectOf(node: AccessibilityNodeInfo): Rect = Rect().also { node.getBoundsInScreen(it) }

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
        ) return true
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
        ) return true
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
        if (text != null && isOnScreen(node, screenW, screenH) && text.equals(target, ignoreCase = true)) return true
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
        if (desc != null && isOnScreen(node, screenW, screenH) && desc.contains(hint, ignoreCase = true)) return node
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
        if (desc != null && isOnScreen(node, screenW, screenH) && desc.equals(target, ignoreCase = true)) return node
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
}
