package com.focusforge.ui

import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.analytics.*

internal const val CHECK_RULES = Long.MIN_VALUE

internal fun Context.recordSignal(pkg: String, feature: String?, shield: Boolean) {
    if (pkg.isBlank()) return
    val name = if (shield) "shown" else "sent"
    getSharedPreferences("local-rule-checks", 0).edit {
        putLong("$name/$pkg/${feature ?: "APP"}", System.currentTimeMillis())
    }
}

internal fun Context.launchable(pkg: String) =
    runCatching { packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)

internal data class RuleCheck(val rule: BlockRule, val build: Long, val available: Boolean, val context: Context) {
    private val prefs = context.getSharedPreferences("local-rule-checks", 0)
    private val key = "result/" + rule.evidenceId(build)
    private val floor = maxOf(build, rule.createdAt.toEpochMilli())
    private fun last(kind: String) = rule.signalKeys().maxOfOrNull { prefs.getLong("$kind/$it", 0L) }
        ?.takeIf { it >= floor } ?: 0L
    val lastSignal get() = maxOf(last("sent"), last("shown"))
    fun status(now: Long) = recentEvidence(available, now, prefs.getLong(key, 0L), last("sent"), last("shown"))
    fun confirm(ok: Boolean) {
        prefs.edit { putLong(key, if (ok) System.currentTimeMillis() else -System.currentTimeMillis()) }
    }
}

@Composable
internal fun ruleChecks(rules: List<BlockRule>): Map<Long, RuleCheck> {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { revision++; onPauseOrDispose {} }
    return remember(rules, revision, context) {
        rules.associate { rule ->
            @Suppress("DEPRECATION")
            val build = runCatching { context.packageManager.getPackageInfo(rule.packageName, 0).lastUpdateTime }.getOrDefault(0L)
            rule.id to RuleCheck(rule, build, context.launchable(rule.packageName), context)
        }
    }
}

internal val Evidence.label get() = when (this) {
    Evidence.UNAVAILABLE -> "App unavailable"
    Evidence.UNTESTED -> "No recent test"
    Evidence.REDIRECT -> "Redirect sent · unconfirmed"
    Evidence.SHIELD -> "Block screen shown"
    Evidence.CONFIRMED -> "You confirmed a block"
    Evidence.FAILED -> "Test failed · check this rule"
}