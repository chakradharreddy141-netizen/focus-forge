package com.focusforge.domain.engine

import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.data.db.FocusPlanDao
import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.data.detectors.SiteAddress
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.model.*
import com.focusforge.service.FocusTimerService
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides whether a given app, feature, or website URL should be blocked right now.
 * Ensures feature-only rules & platform modes NEVER falsely block the whole app.
 */
@Singleton
class BlockRuleEngine @Inject constructor(
    private val blockRuleDao: BlockRuleDao,
    private val blockedSiteDao: BlockedSiteDao,
    private val focusPlanDao: FocusPlanDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository,
    private val unlockSessionManager: UnlockSessionManager
) {

    data class BlockDecision(
        val appName: String,
        val packageName: String,
        val challenge: UnlockChallenge,
        val holdDurationSec: Int = 5,
        val targetSteps: Int = 15,
        val mathOperation: MathOperation = MathOperation.ADDITION,
        val mathDifficulty: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
        val customSentence: String = "",
        val isNuclear: Boolean = false,
        val isStrict: Boolean = false,
        val isBedtime: Boolean = false,
        val isFocusLock: Boolean = false,
        val featureBlocked: FeatureTarget? = null,
        val blockedSitePattern: String? = null,
        val customReason: String? = null,
        val instantBackRedirect: Boolean = false,
        val redirectToInstagramDm: Boolean = false,
        val safeRedirectUrl: String? = null,
        val isSubPathSite: Boolean = false
    )

    suspend fun evaluateApp(
        packageName: String,
        detectedFeatures: Set<FeatureTarget> = emptySet(),
        visibleTexts: List<String> = emptyList(),
        isInstagramDmSafeScreen: Boolean = false,
        resolvedAppName: String? = null
    ): BlockDecision? {
        if (isEmergencyOrDialerPackage(packageName)) return null
        if (unlockSessionManager.isSuppressed(packageName)) return null

        val settings = preferences.getSnapshot()
        val rules = blockRuleDao.getRulesForPackage(packageName)
        val nowTime = LocalTime.now()
        val today = DayOfWeek.from(LocalDate.now())
        val nowInstant = Instant.now()

        evaluateRules(packageName, rules, detectedFeatures, settings, unlockSessionManager, nowTime, today, nowInstant) {
            usageStatsRepository.getTodayMinutesForPackage(packageName)
        }?.let { return it }

        // 2. Active Focus Timer Session (live service or persisted deadline fallback after process kill)
        val hasWholeAppRule = rules.any {
            it.isEnabled && (it.blockType == BlockType.FULL_APP || it.blockType == BlockType.TIME_BUDGET)
        }
        val activeFocus = resolveActiveFocusState(settings, nowInstant)
        if (activeFocus != null) {
            val inActiveTimerTarget = if (activeFocus.packages.isNotEmpty()) {
                packageName in activeFocus.packages
            } else {
                settings.focusBlockDistractions && hasWholeAppRule
            }
            if (inActiveTimerTarget &&
                (activeFocus.mode == FocusBlockMode.STRICT || !unlockSessionManager.isAppUnlocked(packageName))
            ) {
                val appLabel = rules.firstOrNull()?.appName ?: resolvedAppName ?: packageName
                return decisionForFocusMode(
                    appName = appLabel,
                    packageName = packageName,
                    sessionTitle = activeFocus.title,
                    mode = activeFocus.mode
                )
            }
        }

        // 2b. Scheduled Digital Silence FocusPlans matching current day & time window
        val activeScheduledPlan = focusPlanDao.getEnabledPlansOnce().firstOrNull { plan ->
            plan.startTime != null &&
                plan.endTime != null &&
                packageName in plan.blockedPackages &&
                isWithinSchedule(
                    plan.startTime,
                    plan.endTime,
                    plan.daysOfWeek.ifEmpty { DayOfWeek.entries.toSet() },
                    nowTime,
                    today
                )
        }
        if (activeScheduledPlan != null) {
            val mode = activeScheduledPlan.blockMode
            if (mode == FocusBlockMode.STRICT || !unlockSessionManager.isAppUnlocked(packageName)) {
                val appLabel = rules.firstOrNull()?.appName ?: resolvedAppName ?: packageName
                return decisionForFocusMode(
                    appName = appLabel,
                    packageName = packageName,
                    sessionTitle = activeScheduledPlan.title,
                    mode = mode
                )
            }
        }

        // 3. Bedtime Guardian: ONLY applies to FULL_APP / TIME_BUDGET rules
        if (settings.bedtimeEnabled &&
            isWithinBedtime(settings, nowTime) &&
            hasWholeAppRule &&
            !unlockSessionManager.isAppUnlocked(packageName)
        ) {
            return BlockDecision(
                appName = rules.first().appName,
                packageName = packageName,
                challenge = UnlockChallenge.HOLD,
                holdDurationSec = 15,
                isBedtime = true,
                customReason = "Bedtime Guardian is active. Rest your mind."
            )
        }

        // 4. Instagram DMs-Only Mode:
        //    Never exits Instagram!
        //    - If user is in DMs, allow freely.
        //    - If user opens Home Feed, auto-redirect straight into DMs tab/button.
        //    - If user enters Reels / Explore / Stories, snap back / block ONLY that feature.
        if (settings.instagramDmsOnly && packageName == "com.instagram.android" && !isInstagramDmSafeScreen) {
            val hardDistraction = detectedFeatures.firstOrNull {
                it == FeatureTarget.REELS || it == FeatureTarget.EXPLORE || it == FeatureTarget.STORIES
            }
            if (hardDistraction != null &&
                !unlockSessionManager.isFeatureUnlocked(packageName, hardDistraction.name)
            ) {
                return BlockDecision(
                    appName = "Instagram",
                    packageName = packageName,
                    challenge = settings.featureChallengeType,
                    holdDurationSec = settings.featureHoldSec.coerceAtLeast(8),
                    targetSteps = settings.featureTargetSteps,
                    mathOperation = settings.featureMathOp,
                    mathDifficulty = settings.featureMathDiff,
                    customSentence = settings.featureCustomSentence,
                    featureBlocked = hardDistraction,
                    instantBackRedirect = settings.instantFeatureBlock,
                    redirectToInstagramDm = true,
                    customReason = "DMs-Only Mode: Reels, Explore & Stories are blocked."
                )
            }

            if (FeatureTarget.FEED in detectedFeatures) {
                return BlockDecision(
                    appName = "Instagram",
                    packageName = packageName,
                    challenge = UnlockChallenge.NONE,
                    featureBlocked = FeatureTarget.FEED,
                    instantBackRedirect = true,
                    redirectToInstagramDm = true,
                    customReason = "Redirecting to Instagram DMs"
                )
            }
        }

        // 5. YouTube Study Mode:
        //    - Blocks Shorts & Explore features only (never kicks you out of YouTube Home or Search).
        //    - Checks Study Whitelist ONLY when actively watching a video player screen.
        if (settings.youtubeStudyMode && packageName == "com.google.android.youtube") {
            val alwaysBlocked = detectedFeatures.firstOrNull {
                it == FeatureTarget.SHORTS || it == FeatureTarget.EXPLORE
            }
            if (alwaysBlocked != null &&
                !unlockSessionManager.isFeatureUnlocked(packageName, alwaysBlocked.name)
            ) {
                return BlockDecision(
                    appName = "YouTube",
                    packageName = packageName,
                    challenge = settings.featureChallengeType,
                    holdDurationSec = settings.featureHoldSec.coerceAtLeast(10),
                    targetSteps = settings.featureTargetSteps,
                    mathOperation = settings.featureMathOp,
                    mathDifficulty = settings.featureMathDiff,
                    customSentence = settings.featureCustomSentence,
                    featureBlocked = alwaysBlocked,
                    instantBackRedirect = settings.instantFeatureBlock,
                    customReason = "YouTube Study Mode: Shorts & Explore are blocked."
                )
            }

            if (FeatureTarget.RECOMMENDATIONS in detectedFeatures &&
                visibleTexts.isNotEmpty() &&
                !ContentDetectors.matchesStudyWhitelist(visibleTexts, settings.youtubeWhitelistKeywords) &&
                !unlockSessionManager.isFeatureUnlocked(packageName, FeatureTarget.RECOMMENDATIONS.name)
            ) {
                return BlockDecision(
                    appName = "YouTube",
                    packageName = packageName,
                    challenge = settings.featureChallengeType,
                    holdDurationSec = settings.featureHoldSec.coerceAtLeast(10),
                    targetSteps = settings.featureTargetSteps,
                    mathOperation = settings.featureMathOp,
                    mathDifficulty = settings.featureMathDiff,
                    customSentence = settings.featureCustomSentence,
                    featureBlocked = FeatureTarget.RECOMMENDATIONS,
                    instantBackRedirect = false,
                    customReason = "YouTube Study Mode: This video doesn't match your study whitelist."
                )
            }
        }

        return null
    }

    suspend fun evaluateBrowserUrl(
        browserPackage: String,
        rawUrl: String,
        nowTime: LocalTime = LocalTime.now(),
        today: DayOfWeek = DayOfWeek.from(LocalDate.now()),
        nowInstant: Instant = Instant.now()
    ): BlockDecision? {
        if (unlockSessionManager.isSuppressed(browserPackage)) return null
        val settings = preferences.getSnapshot()
        val sites = blockedSiteDao.getEnabledSitesOnce()
        val activeSites = sites.filter { site ->
            val nuclearActive = site.isNuclearMode &&
                (site.nuclearExpiresAt == null || nowInstant.isBefore(site.nuclearExpiresAt))
            nuclearActive || isWithinSchedule(site.scheduleStart, site.scheduleEnd, site.daysOfWeek, nowTime, today)
        }
        val match = ContentDetectors.matchSiteRule(rawUrl, activeSites, settings.adultSiteShieldEnabled)
            ?: return null

        val site = match.site
        val nuclearActive = site?.isNuclearMode == true &&
            (site.nuclearExpiresAt == null || nowInstant.isBefore(site.nuclearExpiresAt))

        if (!nuclearActive && unlockSessionManager.isSiteUnlocked(match.matchedPattern)) {
            return null
        }

        val activeFocus = resolveActiveFocusState(settings, nowInstant)
        return decisionForSiteMatch(
            browserPackage = browserPackage,
            match = match,
            settings = settings,
            isFocusRunning = activeFocus != null,
            focusMode = activeFocus?.mode ?: FocusBlockMode.STRICT,
            rawUrl = rawUrl,
            nowInstant = nowInstant
        )
    }

    private data class ActiveFocusState(
        val title: String,
        val mode: FocusBlockMode,
        val packages: Set<String>
    )

    private fun resolveActiveFocusState(
        settings: FocusForgeSettings,
        nowInstant: Instant
    ): ActiveFocusState? {
        if (FocusTimerService.isRunning) {
            return ActiveFocusState(
                title = FocusTimerService.activePlanTitle.value ?: "Focus Session",
                mode = FocusTimerService.activePlanMode.value,
                packages = FocusTimerService.activePlanPackages
            )
        }
        if (settings.activeTimerPausedRemainingMs == 0L &&
            settings.activeTimerEndEpochMs > nowInstant.toEpochMilli()
        ) {
            val mode = runCatching { FocusBlockMode.valueOf(settings.activeTimerMode) }
                .getOrDefault(FocusBlockMode.STRICT)
            return ActiveFocusState(
                title = settings.activeTimerTitle.ifBlank { "Focus Session" },
                mode = mode,
                packages = settings.activeTimerPackages
            )
        }
        return null
    }

    companion object {
        internal suspend fun evaluateRules(
            packageName: String,
            rules: List<BlockRule>,
            detectedFeatures: Set<FeatureTarget>,
            settings: FocusForgeSettings,
            unlockSessionManager: UnlockSessionManager,
            nowTime: LocalTime,
            today: DayOfWeek,
            nowInstant: Instant,
            usedMinutes: suspend () -> Int
        ): BlockDecision? {
            // 1. Evaluate explicit per-app BlockRules in deterministic priority:
            //    Nuclear > FULL_APP > TIME_BUDGET > FEATURE_ONLY
            val orderedRules = rules.filter { it.isEnabled }.sortedBy { rule ->
                when {
                    rule.isNuclearMode && (rule.nuclearExpiresAt == null || nowInstant.isBefore(rule.nuclearExpiresAt)) -> 0
                    rule.blockType == BlockType.FULL_APP -> 1
                    rule.blockType == BlockType.TIME_BUDGET -> 2
                    else -> 3
                }
            }

            for (rule in orderedRules) {
                if (rule.isNuclearMode) {
                    val expires = rule.nuclearExpiresAt
                    if (expires == null || nowInstant.isBefore(expires)) {
                        return BlockDecision(
                            appName = rule.appName,
                            packageName = packageName,
                            challenge = UnlockChallenge.NONE,
                            isNuclear = true,
                            isStrict = true,
                            customReason = "Nuclear Mode active. Zero overrides until timer ends."
                        )
                    }
                }

                if (!isWithinSchedule(rule.scheduleStart, rule.scheduleEnd, rule.daysOfWeek, nowTime, today)) {
                    continue
                }

                when (rule.blockType) {
                    BlockType.FULL_APP -> {
                        if (!unlockSessionManager.isAppUnlocked(packageName)) {
                            return BlockDecision(
                                appName = rule.appName,
                                packageName = packageName,
                                challenge = if (rule.isStrictMode) UnlockChallenge.NONE else rule.unlockChallenge,
                                holdDurationSec = rule.holdDurationSec,
                                targetSteps = rule.targetSteps,
                                mathOperation = rule.mathOperation,
                                mathDifficulty = rule.mathDifficulty,
                                customSentence = rule.customSentence,
                                isStrict = rule.isStrictMode
                            )
                        }
                    }
                    BlockType.TIME_BUDGET -> {
                        val budget = rule.dailyBudgetMinutes ?: 30
                        val usedToday = usedMinutes()
                        if (usedToday >= budget && !unlockSessionManager.isAppUnlocked(packageName)) {
                            return BlockDecision(
                                appName = rule.appName,
                                packageName = packageName,
                                challenge = if (rule.isStrictMode) UnlockChallenge.NONE else rule.unlockChallenge,
                                holdDurationSec = rule.holdDurationSec,
                                targetSteps = rule.targetSteps,
                                mathOperation = rule.mathOperation,
                                mathDifficulty = rule.mathDifficulty,
                                customSentence = rule.customSentence,
                                isStrict = rule.isStrictMode,
                                customReason = "Daily budget reached (${usedToday}m / ${budget}m used today)."
                            )
                        }
                    }
                    BlockType.FEATURE_ONLY -> {
                        val matchedFeature = detectedFeatures.firstOrNull {
                            it in rule.featureTargets && !unlockSessionManager.isFeatureUnlocked(packageName, it.name)
                        }
                        if (matchedFeature != null) {
                            val useInstant = settings.instantFeatureBlock && !rule.isStrictMode
                            return BlockDecision(
                                appName = rule.appName,
                                packageName = packageName,
                                challenge = rule.unlockChallenge,
                                holdDurationSec = rule.holdDurationSec,
                                targetSteps = rule.targetSteps,
                                mathOperation = rule.mathOperation,
                                mathDifficulty = rule.mathDifficulty,
                                customSentence = rule.customSentence,
                                isStrict = rule.isStrictMode,
                                featureBlocked = matchedFeature,
                                instantBackRedirect = useInstant
                            )
                        }
                    }
                }
            }

            return null
        }

        private val EMERGENCY_SAFE_PACKAGES = setOf(
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.oneplus.dialer",
            "com.oplus.dialer",
            "com.android.contacts",
            "com.android.emergency",
            "com.google.android.apps.safetyhub"
        )

        fun isEmergencyOrDialerPackage(packageName: String): Boolean {
            if (packageName in EMERGENCY_SAFE_PACKAGES) return true
            val lower = packageName.lowercase()
            return lower.endsWith(".dialer") ||
                lower.endsWith(".telecom") ||
                lower == "com.android.incallui"
        }

        fun isWithinSchedule(
            start: LocalTime?,
            end: LocalTime?,
            daysOfWeek: Set<DayOfWeek>,
            now: LocalTime,
            today: DayOfWeek
        ): Boolean {
            if (start == null || end == null) return true
            val activeDays = daysOfWeek.ifEmpty { DayOfWeek.entries.toSet() }

            return if (start <= end) {
                today in activeDays && !now.isBefore(start) && !now.isAfter(end)
            } else {
                // Overnight wrap: pre-midnight portion belongs to today; post-midnight portion belongs to yesterday.
                (!now.isBefore(start) && today in activeDays) ||
                    (!now.isAfter(end) && today.minus(1) in activeDays)
            }
        }

        fun isWithinBedtime(settings: FocusForgeSettings, now: LocalTime): Boolean {
            val start = LocalTime.of(settings.bedtimeStartHour, settings.bedtimeStartMinute)
            val end = LocalTime.of(settings.bedtimeEndHour, settings.bedtimeEndMinute)
            return isWithinSchedule(start, end, DayOfWeek.entries.toSet(), now, DayOfWeek.MONDAY)
        }

        fun decisionForFocusMode(
            appName: String,
            packageName: String,
            sessionTitle: String,
            mode: FocusBlockMode
        ): BlockDecision = when (mode) {
            FocusBlockMode.NORMAL -> BlockDecision(
                appName = appName,
                packageName = packageName,
                challenge = UnlockChallenge.HOLD,
                holdDurationSec = 5,
                isFocusLock = false,
                isStrict = false,
                customReason = "$sessionTitle (Normal Mode): Pause 5s if you really need this."
            )
            FocusBlockMode.FOCUS -> BlockDecision(
                appName = appName,
                packageName = packageName,
                challenge = UnlockChallenge.HOLD,
                holdDurationSec = 15,
                isFocusLock = true,
                isStrict = false,
                customReason = "$sessionTitle (Focus Mode): Guarding your quiet space."
            )
            FocusBlockMode.STRICT -> BlockDecision(
                appName = appName,
                packageName = packageName,
                challenge = UnlockChallenge.NONE,
                isFocusLock = true,
                isStrict = true,
                customReason = "$sessionTitle (Strict Mode): Locked until session ends."
            )
        }

        data class SafeBrowserRedirect(
            val safeUrl: String,
            val isSubPath: Boolean
        )

        fun resolveSafeBrowserRedirect(pattern: String, rawUrl: String? = null): SafeBrowserRedirect {
            val rule = SiteAddress.parse(pattern)
            if (rule != null && rule.path.isNotEmpty()) {
                val current = rawUrl?.let { SiteAddress.parse(it) }
                val target = current?.takeIf { it.matches(rule) } ?: rule
                return SafeBrowserRedirect(safeUrl = "https://${target.authority}/", isSubPath = true)
            }
            return SafeBrowserRedirect(safeUrl = "https://www.google.com/", isSubPath = false)
        }

        fun decisionForSiteMatch(
            browserPackage: String,
            match: ContentDetectors.SiteMatch,
            settings: FocusForgeSettings,
            isFocusRunning: Boolean,
            focusMode: FocusBlockMode,
            rawUrl: String? = null,
            nowInstant: Instant = Instant.now()
        ): BlockDecision {
            val redirect = resolveSafeBrowserRedirect(match.matchedPattern, rawUrl)
            val site = match.site
            if (site == null || match.isAdultShieldMatch) {
                val isFocusStrict = isFocusRunning && settings.focusBlockDistractions
                return BlockDecision(
                    appName = "Browser",
                    packageName = browserPackage,
                    challenge = UnlockChallenge.NONE,
                    isStrict = true,
                    isFocusLock = isFocusStrict,
                    blockedSitePattern = match.matchedPattern,
                    customReason = "Adult & NSFW Shield blocked: \"${match.matchedPattern}\"",
                    safeRedirectUrl = redirect.safeUrl,
                    isSubPathSite = redirect.isSubPath
                )
            }

            val nuclearActive = site.isNuclearMode &&
                (site.nuclearExpiresAt == null || nowInstant.isBefore(site.nuclearExpiresAt))
            if (nuclearActive) {
                return BlockDecision(
                    appName = site.pattern,
                    packageName = browserPackage,
                    challenge = UnlockChallenge.NONE,
                    isNuclear = true,
                    isStrict = true,
                    blockedSitePattern = site.pattern,
                    customReason = "Nuclear Mode active on \"${site.pattern}\".",
                    safeRedirectUrl = redirect.safeUrl,
                    isSubPathSite = redirect.isSubPath
                )
            }

            val isFocusStrict = isFocusRunning && settings.focusBlockDistractions && focusMode == FocusBlockMode.STRICT
            if (site.isStrictMode || isFocusStrict) {
                return BlockDecision(
                    appName = site.pattern,
                    packageName = browserPackage,
                    challenge = UnlockChallenge.NONE,
                    isStrict = true,
                    isFocusLock = isFocusStrict,
                    blockedSitePattern = site.pattern,
                    customReason = if (isFocusStrict) {
                        "Focus Session is running. \"${site.pattern}\" stays locked until the timer completes."
                    } else {
                        "Strict Mode active on \"${site.pattern}\"."
                    },
                    instantBackRedirect = site.snapBackToSafeUrl && redirect.isSubPath && !isFocusStrict,
                    safeRedirectUrl = redirect.safeUrl,
                    isSubPathSite = redirect.isSubPath
                )
            }

            return BlockDecision(
                appName = site.pattern,
                packageName = browserPackage,
                challenge = site.unlockChallenge,
                holdDurationSec = site.holdDurationSec,
                targetSteps = site.targetSteps,
                mathOperation = site.mathOperation,
                mathDifficulty = site.mathDifficulty,
                customSentence = site.customSentence,
                isStrict = false,
                blockedSitePattern = site.pattern,
                customReason = "Website shield matched: \"${site.pattern}\"",
                instantBackRedirect = site.snapBackToSafeUrl && redirect.isSubPath,
                safeRedirectUrl = redirect.safeUrl,
                isSubPathSite = redirect.isSubPath
            )
        }

        fun classifyAppIntent(packageName: String, appName: String): AppIntentCategory {
            val lowerPkg = packageName.lowercase()
            val lowerName = appName.lowercase()
            val distractingMarkers = listOf(
                "youtube", "instagram", "twitter", "facebook", "snapchat", "reddit",
                "tiktok", "netflix", "primevideo", "hotstar", "spotify", "twitch",
                "pinterest", "discord", "game", "pubg", "bgmi", "freefire", "clash"
            )
            val essentialMarkers = listOf(
                "dialer", "phone", "contacts", "messaging", "mms", "clock", "alarm",
                "deskclock", "calculator", "camera", "calendar", "settings", "emergency",
                "health", "fit", "upi", "pay", "bank", "maps"
            )
            return when {
                distractingMarkers.any { it in lowerPkg || it in lowerName } -> AppIntentCategory.DISTRACTING
                essentialMarkers.any { it in lowerPkg || it in lowerName } -> AppIntentCategory.ESSENTIAL
                else -> AppIntentCategory.NEUTRAL
            }
        }
    }
}
