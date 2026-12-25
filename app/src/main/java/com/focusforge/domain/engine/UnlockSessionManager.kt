package com.focusforge.domain.engine

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages temporary unlock passes granted after completing an unlock challenge.
 * Prevents the overlay from immediately re-triggering for a few mindful minutes,
 * and allows Focus/Nuclear mode to revoke active passes immediately.
 */
@Singleton
class UnlockSessionManager @Inject constructor() {

    private val activePasses = ConcurrentHashMap<String, Long>()
    private val briefSuppressions = ConcurrentHashMap<String, Long>()

    fun suppressBriefly(packageName: String, durationMs: Long = 1600L) {
        briefSuppressions[packageName] = System.currentTimeMillis() + durationMs
    }

    fun isSuppressed(packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = briefSuppressions[packageName] ?: return false
        if (nowMs >= exp) {
            briefSuppressions.remove(packageName)
            return false
        }
        return true
    }

    fun grantAppPass(packageName: String, durationMinutes: Int) {
        val expiresAt = System.currentTimeMillis() + durationMinutes.coerceAtLeast(1) * 60_000L
        activePasses[appKey(packageName)] = expiresAt
    }

    fun grantFeaturePass(packageName: String, featureName: String, durationMinutes: Int) {
        val expiresAt = System.currentTimeMillis() + durationMinutes.coerceAtLeast(1) * 60_000L
        activePasses[featureKey(packageName, featureName)] = expiresAt
    }

    fun grantSitePass(sitePattern: String, durationMinutes: Int) {
        val expiresAt = System.currentTimeMillis() + durationMinutes.coerceAtLeast(1) * 60_000L
        activePasses[siteKey(sitePattern)] = expiresAt
    }

    fun isAppUnlocked(packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = activePasses[appKey(packageName)] ?: return false
        if (nowMs >= exp) {
            activePasses.remove(appKey(packageName), exp)
            return false
        }
        return true
    }

    fun isFeatureUnlocked(
        packageName: String,
        featureName: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isAppUnlocked(packageName, nowMs)) return true
        val key = featureKey(packageName, featureName)
        val exp = activePasses[key] ?: return false
        if (nowMs >= exp) {
            activePasses.remove(key, exp)
            return false
        }
        return true
    }

    fun isSiteUnlocked(sitePattern: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val key = siteKey(sitePattern)
        val exp = activePasses[key] ?: return false
        if (nowMs >= exp) {
            activePasses.remove(key, exp)
            return false
        }
        return true
    }

    // An explicit new block should take effect even during a previous five-minute pass.
    fun revokeAppAccess(packageName: String) {
        activePasses.remove(appKey(packageName))
        val prefix = featureKey(packageName, "")
        activePasses.keys.removeIf { it.startsWith(prefix) }
        briefSuppressions.remove(packageName)
    }

    // A stale button must never revoke a newly granted pass.
    data class Pass(val key: String, val expiresAt: Long)

    fun currentPasses(now: Long = System.currentTimeMillis()): List<Pass> =
        activePasses.entries.mapNotNull { (key, expiry) ->
            if (expiry > now) Pass(key, expiry) else {
                activePasses.remove(key, expiry)
                null
            }
        }.sortedBy { it.expiresAt }

    fun end(pass: Pass) = activePasses.remove(pass.key, pass.expiresAt)

    fun revokeAll() {
        activePasses.clear()
    }

    private fun appKey(pkg: String) = "app:$pkg"
    private fun featureKey(pkg: String, feature: String) = "feat:$pkg:$feature"
    private fun siteKey(pattern: String) = "site:${pattern.lowercase()}"
}
