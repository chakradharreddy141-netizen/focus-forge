package com.focusforge.worker

import android.content.Context
import android.content.Intent
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.service.BlockForegroundService
import com.focusforge.widget.FocusForgeWidgetProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Periodic watchdog (15m) to maintain reliable background enforcement:
 * 1. Syncs UsageStats for accurate screen time & daily budget checks
 * 2. Expires finished Nuclear Mode locks cleanly
 * 3. Restarts BlockForegroundService if killed while rules are active
 * 4. Refreshes the home screen widget
 */
@HiltWorker
class ServiceWatchdogWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val blockRuleDao: BlockRuleDao,
    private val usageStatsRepository: UsageStatsRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // 1. Sync today's UsageStats
        runCatching { usageStatsRepository.syncToday() }

        // 2. Expire finished Nuclear Mode rules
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

        // 3. Ensure foreground protection service stays alive if any rules are active
        if (rules.any { it.isEnabled }) {
            runCatching {
                applicationContext.startForegroundService(
                    Intent(applicationContext, BlockForegroundService::class.java)
                )
            }
        }

        // 4. Refresh home screen widget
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
