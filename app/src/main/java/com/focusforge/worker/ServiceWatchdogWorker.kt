package com.focusforge.worker

import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.service.BlockForegroundService
import com.focusforge.service.FocusTimerService
import com.focusforge.widget.FocusForgeWidgetProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Periodic watchdog (15m) to maintain reliable background enforcement:
 * 1. Syncs UsageStats for accurate screen time & daily budget checks
 * 2. Expires finished Nuclear Mode locks cleanly
 * 3. Restores active persisted FocusTimerService if killed by OEM battery manager
 * 4. Restarts BlockForegroundService if killed while rules are active
 * 5. Refreshes the home screen widget
 */
@HiltWorker
class ServiceWatchdogWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val blockRuleDao: BlockRuleDao,
    private val blockedSiteDao: BlockedSiteDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // 1. Sync today's UsageStats
        runCatching { usageStatsRepository.syncToday() }

        // 2. Expire finished Nuclear Mode rules & sites
        val now = Instant.now()
        val rules = blockRuleDao.getAllRulesOnce()
        for (rule in rules) {
            val exp = rule.nuclearExpiresAt
            if (rule.isNuclearMode && exp != null && now.isAfter(exp)) {
                blockRuleDao.updateRule(
                    rule.copy(isNuclearMode = false, nuclearExpiresAt = null)
                )
            }
        }
        val sites = blockedSiteDao.getAllSitesOnce()
        for (site in sites) {
            val exp = site.nuclearExpiresAt
            if (site.isNuclearMode && exp != null && now.isAfter(exp)) {
                blockedSiteDao.insertSite(
                    site.copy(isNuclearMode = false, nuclearExpiresAt = null)
                )
            }
        }

        // 3. Restore active FocusTimerService if OEM killed it mid-session
        val settings = preferences.getSnapshot()
        val nowMs = System.currentTimeMillis()
        if (!FocusTimerService.isRunning &&
            settings.activeTimerPausedRemainingMs == 0L &&
            settings.activeTimerEndEpochMs > nowMs
        ) {
            runCatching {
                applicationContext.startForegroundService(
                    Intent(applicationContext, FocusTimerService::class.java).apply {
                        action = FocusTimerService.ACTION_RESTORE
                    }
                )
            }
        }

        // 4. Ensure foreground protection service stays alive if any rules or sites are active
        if (rules.any { it.isEnabled } || sites.any { it.isEnabled }) {
            runCatching {
                applicationContext.startForegroundService(
                    Intent(applicationContext, BlockForegroundService::class.java)
                )
            }
        }

        // 5. Refresh home screen widget
        runCatching { FocusForgeWidgetProvider.requestUpdate(applicationContext) }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "focusforge_watchdog"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ServiceWatchdogWorker>(
                15, TimeUnit.MINUTES
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
