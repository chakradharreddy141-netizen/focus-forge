package com.focusforge.ui.overlay

import com.focusforge.ui.recordSignal
import com.focusforge.ui.appliesAt
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.focusforge.ui.dailyPlan
import com.focusforge.ui.personality.choicePlan
import com.focusforge.domain.analytics.ChoicePlan
import java.time.LocalDateTime
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.focusforge.data.db.BehaviorEventDao
import com.focusforge.data.db.DailyStepLogDao
import com.focusforge.data.db.JournalEntryDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.*
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.ui.theme.FocusForgeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.collectAsState
import javax.inject.Inject

/**
 * Full-screen distraction shield shown when a blocked app, feature, or URL is detected.
 * Safely redirects sub-path browser traps back to the parent domain without closing the browser.
 */
@AndroidEntryPoint
class BlockOverlayActivity : ComponentActivity() {

    @Inject lateinit var unlockSessionManager: UnlockSessionManager
    @Inject lateinit var journalEntryDao: JournalEntryDao
    @Inject lateinit var ledger: com.focusforge.data.db.DailyProgressLogDao
    @Inject lateinit var behaviorEventDao: BehaviorEventDao
    @Inject lateinit var dailyStepLogDao: DailyStepLogDao
    @Inject lateinit var preferences: FocusForgePreferences

    private var outcomeLogged = false
    private var voluntaryChoice = false
    private var backHandler: OnBackPressedCallback? = null
    private var overlayJob: kotlinx.coroutines.Job? = null

    private val ticket get() = intent.getLongExtra("encounter", -1L)

    override fun onStart() {
        super.onStart()
        BlockAccessibilityService.encounters.visible(ticket)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ticket >= 0 &&
            intent.getStringExtra("blocked_site") == null && !intent.getBooleanExtra("is_focus_lock", false)) {
            recordSignal(intent.getStringExtra("package_name").orEmpty(), intent.getStringExtra("feature_blocked"), true)
        }
    }

    override fun onStop() {
        BlockAccessibilityService.encounters.release(ticket)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        BlockAccessibilityService.encounters.visible(ticket)
        outcomeLogged = false
        renderOverlay(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        renderOverlay(intent)
    }

    private fun renderOverlay(currentIntent: Intent) {
        val pkgName = currentIntent.getStringExtra("package_name") ?: ""
        val appName = currentIntent.getStringExtra("app_name") ?: "this app"
        val challengeType = currentIntent.getStringExtra("challenge_type")
            ?.let { runCatching { UnlockChallenge.valueOf(it) }.getOrNull() }
            ?: UnlockChallenge.HOLD
        val holdDuration = currentIntent.getIntExtra("hold_duration", 5).coerceIn(2, 120)
        val targetSteps = currentIntent.getIntExtra("target_steps", 15).coerceIn(5, 200)
        val mathOperation = currentIntent.getStringExtra("math_operation")
            ?.let { runCatching { MathOperation.valueOf(it) }.getOrNull() }
            ?: MathOperation.ADDITION
        val mathDifficulty = currentIntent.getStringExtra("math_difficulty")
            ?.let { runCatching { ChallengeDifficulty.valueOf(it) }.getOrNull() }
            ?: ChallengeDifficulty.MEDIUM
        val customSentence = currentIntent.getStringExtra("custom_sentence") ?: ""
        val featureBlocked = currentIntent.getStringExtra("feature_blocked")
        val blockedSite = currentIntent.getStringExtra("blocked_site")
        val safeRedirectUrl = currentIntent.getStringExtra("safe_redirect_url")
        val isSubPathSite = currentIntent.getBooleanExtra("is_sub_path_site", false)
        val isNuclear = currentIntent.getBooleanExtra("is_nuclear", false)
        val isStrict = currentIntent.getBooleanExtra("is_strict", false)
        val isBedtime = currentIntent.getBooleanExtra("is_bedtime", false)
        val isFocusLock = currentIntent.getBooleanExtra("is_focus_lock", false)
        val customReason = currentIntent.getStringExtra("custom_reason")
        val grayscaleCue = currentIntent.getBooleanExtra("grayscale_cue", true)

        voluntaryChoice = !isNuclear && !isFocusLock && !isStrict && challengeType != UnlockChallenge.NONE
        backHandler?.remove()
        backHandler = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitSafely(pkgName, appName, featureBlocked, blockedSite, safeRedirectUrl, isSubPathSite, isNuclear)
            }
        }.also { onBackPressedDispatcher.addCallback(this, it) }

        overlayJob?.cancel()
        overlayJob = lifecycleScope.launch {
            val settings = preferences.getSnapshot()
            val now = LocalDateTime.now()
            val plan = choicePlan()?.takeIf { it.applies(now) && voluntaryChoice }
            val maxMinutes = plan?.limit(settings.unlockGraceMinutes, now) ?: settings.unlockGraceMinutes.coerceAtLeast(1)
            val recent = behaviorEventDao.getEventsSince(System.currentTimeMillis() - 30 * 60_000L).map { events ->
                events.count { it.packageName == pkgName && it.eventType == BehaviorEventType.APP_UNLOCKED &&
                    it.timestamp.toEpochMilli() >= System.currentTimeMillis() - 30 * 60_000L }
            }
            setContent {
                androidx.compose.runtime.key(currentIntent) {
                    FocusForgeTheme(amoledDark = true, dynamicColor = false) {
                        val escapeTabAction: (() -> Unit)? = if (blockedSite != null && !isSubPathSite && !safeRedirectUrl.isNullOrBlank()) {
                            {
                                recordResisted(pkgName, appName, blockedSite)
                                redirectBrowserToUrl(pkgName, safeRedirectUrl)
                            }
                        } else null

                        val recentCount = recent.collectAsState(initial = 0).value
                        BlockOverlayScreen(
                            appName = appName,
                            challengeType = challengeType,
                            holdDurationSec = com.focusforge.domain.analytics.holdSeconds(holdDuration,
                                recentCount, getSharedPreferences("quick-study", 0)
                                    .getBoolean("extraHold", false) && voluntaryChoice),
                            targetSteps = targetSteps,
                            mathOperation = mathOperation,
                            mathDifficulty = mathDifficulty,
                            customSentence = customSentence,
                            featureBlocked = featureBlocked,
                            blockedSite = blockedSite,
                            safeRedirectUrl = safeRedirectUrl,
                            isSubPathSite = isSubPathSite,
                            isNuclear = isNuclear,
                            isStrict = isStrict,
                            isBedtime = isBedtime,
                            isFocusLock = isFocusLock,
                            customReason = customReason,
                            grayscaleCue = grayscaleCue,
                            askJournalOnUnlock = settings.askJournalOnUnlock,
                            graceMinutes = maxMinutes,
                            plan = plan,
                            recentUnlocks = recentCount,
                            onGoBack = {
                                exitSafely(pkgName, appName, featureBlocked, blockedSite, safeRedirectUrl, isSubPathSite, isNuclear)
                            },
                            onEscapeBrowserTab = escapeTabAction,
                            onCompleteUnlock = { mood, reason, requested ->
                                val atGrant = LocalDateTime.now()
                                val activePlan = choicePlan()?.takeIf { it.applies(atGrant) }
                                val grantLimit = activePlan?.limit(settings.unlockGraceMinutes, atGrant) ?: maxMinutes
                                val allowed = requested.coerceIn(1, minOf(grantLimit, maxMinutes))
                                if (outcomeLogged || intent !== currentIntent || !voluntaryChoice) return@BlockOverlayScreen
                                outcomeLogged = true
                                lifecycleScope.launch grant@{
                                    val resolvedReason = reason.ifBlank {
                                        when {
                                            blockedSite != null -> "Opened $blockedSite"
                                            featureBlocked != null -> "Opened ${featureBlocked.lowercase()} in $appName"
                                            else -> "Mindful unlock ($appName)"
                                        }
                                    }
                                    if (mood != null) {
                                        journalEntryDao.insertEntry(
                                            JournalEntry(
                                                packageName = pkgName,
                                                reason = resolvedReason,
                                                mood = mood
                                            )
                                        )
                                    }
                                    val stepsEarned = if (challengeType == UnlockChallenge.STEPS) targetSteps else 0
                                    if (stepsEarned > 0) {
                                        val today = LocalDate.now()
                                        val existing = dailyStepLogDao.getForDate(today)
                                        val updatedChallenge = (existing?.challengeSteps ?: 0) + stepsEarned
                                        val updatedTotal = maxOf(existing?.totalSteps ?: 0, updatedChallenge)
                                        dailyStepLogDao.upsert(
                                            DailyStepLog(
                                                date = today,
                                                totalSteps = updatedTotal,
                                                challengeSteps = updatedChallenge
                                            )
                                        )
                                    }
                                    if (intent !== currentIntent) return@grant
                                    ledger.recordChoice(
                                        BehaviorEvent(
                                            eventType = BehaviorEventType.APP_UNLOCKED,
                                            packageName = pkgName,
                                            appName = appName,
                                            detail = resolvedReason,
                                            mood = mood,
                                            stepsEarned = stepsEarned
                                        )
                                    )
                                    if (intent !== currentIntent) return@grant
                                    when {
                                        blockedSite != null ->
                                            unlockSessionManager.grantSitePass(blockedSite, allowed)
                                        featureBlocked != null ->
                                            unlockSessionManager.grantFeaturePass(pkgName, featureBlocked, allowed)
                                        else ->
                                            unlockSessionManager.grantAppPass(pkgName, allowed)
                                    }
                                    BlockAccessibilityService.recheckAfterPass(pkgName, allowed)
                                    finish()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun recordResisted(pkgName: String, appName: String, detail: String) {
        if (voluntaryChoice && !outcomeLogged && pkgName.isNotBlank()) {
            outcomeLogged = true
            // The wall finishes immediately. Let this one Room write finish on exit.
            lifecycleScope.launch(kotlinx.coroutines.NonCancellable) {
                ledger.recordChoice(
                    BehaviorEvent(
                        eventType = BehaviorEventType.URGE_RESISTED,
                        packageName = pkgName,
                        appName = appName,
                        detail = detail
                    )
                )
            }
        }
    }

    private fun redirectBrowserToUrl(browserPackage: String, targetUrl: String) {
        unlockSessionManager.suppressBriefly(browserPackage, 2000L)
        val launched = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, targetUrl.toUri()).apply {
                setPackage(browserPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(viewIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            goToDeviceHome()
        } else {
            finish()
        }
    }

    private fun goToDeviceHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun exitSafely(
        pkgName: String,
        appName: String,
        featureBlocked: String?,
        blockedSite: String?,
        safeRedirectUrl: String?,
        isSubPathSite: Boolean,
        isNuclear: Boolean
    ) {
        recordResisted(pkgName, appName, featureBlocked ?: blockedSite ?: "FULL_APP")

        when {
            isSubPathSite && !safeRedirectUrl.isNullOrBlank() && pkgName.isNotBlank() ->
                redirectBrowserToUrl(pkgName, safeRedirectUrl)
            featureBlocked != null && !isNuclear -> {
                unlockSessionManager.suppressBriefly(pkgName, 1600L)
                finish()
                BlockAccessibilityService.requestDelayedBack(280L)
            }
            else -> goToDeviceHome()
        }
    }
}

@Composable
fun BlockOverlayScreen(
    appName: String,
    challengeType: UnlockChallenge,
    holdDurationSec: Int,
    targetSteps: Int,
    mathOperation: MathOperation,
    mathDifficulty: ChallengeDifficulty,
    customSentence: String,
    featureBlocked: String?,
    blockedSite: String?,
    safeRedirectUrl: String? = null,
    isSubPathSite: Boolean = false,
    isNuclear: Boolean,
    isStrict: Boolean,
    isBedtime: Boolean,
    isFocusLock: Boolean,
    customReason: String?,
    grayscaleCue: Boolean,
    askJournalOnUnlock: Boolean,
    graceMinutes: Int,
    onGoBack: () -> Unit,
    onEscapeBrowserTab: (() -> Unit)? = null,
    recentUnlocks: Int,
    plan: ChoicePlan? = null,
    onCompleteUnlock: (JournalMood?, String, Int) -> Unit
) {
    var challengeSolved by remember(appName, challengeType) { mutableStateOf(false) }

    val gradientColors = when {
        isNuclear -> listOf(Color(0xFF1A0000), Color(0xFF3A0505), Color(0xFF120000))
        isFocusLock -> listOf(Color(0xFF0A141E), Color(0xFF112233), Color(0xFF070C12))
        grayscaleCue || isBedtime -> listOf(Color(0xFF0A0A0A), Color(0xFF161616), Color(0xFF0C0C0C))
        else -> listOf(Color(0xFF0D0D0D), Color(0xFF1A1A2E), Color(0xFF16213E))
    }

    val accentColor = when {
        isNuclear -> Color(0xFFFF5252)
        isFocusLock -> Color(0xFF64FFDA)
        grayscaleCue || isBedtime -> Color(0xFFD0D5DD)
        else -> Color(0xFFFFC181)
    }

    val safeGoBackLabel = remember(isSubPathSite, safeRedirectUrl) {
        if (isSubPathSite && !safeRedirectUrl.isNullOrBlank()) {
            val host = safeRedirectUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')
            "Back to $host"
        } else {
            "Go Back"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(28.dp)
        ) {
            if (!challengeSolved) {
                Icon(
                    imageVector = when {
                        isNuclear -> Icons.Default.Warning
                        isFocusLock -> Icons.Default.Timer
                        isBedtime -> Icons.Default.Bedtime
                        else -> Icons.Default.Lock
                    },
                    contentDescription = "Blocked",
                    tint = accentColor,
                    modifier = Modifier.size(36.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                val headline = when {
                    isNuclear -> "NUCLEAR MODE"
                    isFocusLock -> "FOCUS SESSION ACTIVE"
                    isBedtime -> "Night lock"
                    isStrict -> "STRICT BLOCK"
                    else -> "Do you need this now?"
                }

                Text(
                    text = headline,
                    color = Color.White,
                    fontSize = 27.sp,
                    lineHeight = 31.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                val subtitle = customReason ?: when {
                    blockedSite != null -> "Access to \"$blockedSite\" is blocked."
                    featureBlocked != null -> "${featureBlocked.lowercase().replaceFirstChar { it.uppercase() }} in $appName is blocked."
                    else -> "You chose to protect your time from $appName."
                }

                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))
                if (plan != null) {
                    Text(plan.response.action, color = accentColor, textAlign = TextAlign.Center)
                    if (plan.brief) Text("Your plan · 1 minute per pass", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (!challengeSolved && recentUnlocks >= 2 && !isStrict && !isNuclear && !isFocusLock) {
                val prompt = if (plan != null) "" else androidx.compose.ui.platform.LocalContext.current.dailyPlan()
                    .trigger?.takeIf { it.appliesAt(LocalDateTime.now().hour) }?.action
                var breathing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                var remaining by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(10) }
                androidx.compose.runtime.LaunchedEffect(breathing) {
                    if (breathing) {
                        while (remaining > 0) {
                            kotlinx.coroutines.delay(1000)
                            remaining--
                        }
                        breathing = false
                    }
                }
                Text("$recentUnlocks passes in 30 minutes. " + (prompt ?: "What did you open this for?"),
                    color = accentColor, textAlign = TextAlign.Center)
                if (remaining > 0) {
                    androidx.compose.material3.TextButton(onClick = { breathing = true }, enabled = !breathing) {
                        Text(if (breathing) "Pause · $remaining s" else "Take a 10-second pause", color = Color.White)
                    }
                } else {
                    androidx.compose.material3.Button(onClick = onGoBack) { Text("Leave this app") }
                }
            }
            if (challengeSolved && askJournalOnUnlock) {
                MicroJournalStep(
                    appName = appName,
                    graceMinutes = graceMinutes,
                    accentColor = accentColor,
                    onGoBack = onGoBack,
                    onConfirmUnlock = { mood, note, minutes -> onCompleteUnlock(mood, note, minutes) }
                )
            } else {
                val finishUnlock = {
                    if (askJournalOnUnlock) {
                        challengeSolved = true
                    } else {
                        onCompleteUnlock(null, "", graceMinutes)
                    }
                }

                if (isNuclear || isFocusLock || isStrict || challengeType == UnlockChallenge.NONE) {
                    StrictWall(
                        onGoBack = onGoBack,
                        goBackLabel = safeGoBackLabel,
                        secondaryLabel = if (onEscapeBrowserTab != null) "Open Safe Search Tab (Keep Browser Open)" else null,
                        onSecondaryAction = onEscapeBrowserTab
                    )
                } else {
                    androidx.compose.material3.FilledTonalButton(onClick = onGoBack,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (safeGoBackLabel == "Go Back") "Leave now" else safeGoBackLabel)
                    }
                    Spacer(Modifier.height(14.dp))
                    when (challengeType) {
                        UnlockChallenge.HOLD -> HoldToUnlock(
                            durationSec = holdDurationSec,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.MATH -> MathChallenge(
                            operation = mathOperation,
                            difficulty = mathDifficulty,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.TYPE_SENTENCE -> TypeChallenge(
                            customSentence = customSentence,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.STEPS -> StepsChallenge(
                            targetSteps = targetSteps,
                            accentColor = accentColor,
                            onGoBack = onGoBack,
                            onUnlocked = finishUnlock
                        )
                        UnlockChallenge.NONE -> StrictWall(onGoBack = onGoBack, goBackLabel = safeGoBackLabel)
                    }
                    if (onEscapeBrowserTab != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onEscapeBrowserTab,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.8f))
                        ) {
                            Text("Open Safe Search Tab (Keep Browser Open)")
                        }
                    }
                }
            }
        }
    }
}
