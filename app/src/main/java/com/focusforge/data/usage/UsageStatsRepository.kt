package com.focusforge.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import com.focusforge.data.db.UsageLogDao
import com.focusforge.domain.model.UsageLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queries Android's UsageStatsManager using UsageEvents for accurate daily foreground duration
 * and open counts, then persists synced records into Room's UsageLog table.
 */
@Singleton
class UsageStatsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usageLogDao: UsageLogDao
) {
    data class AppUsageSummary(
        val packageName: String,
        val appName: String,
        val totalMinutes: Int,
        val openCount: Int
    )

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Syncs usage stats for the last [daysBack] days (default 7 days including today)
     * while preserving existing blockedCount counters in Room.
     */
    suspend fun syncRecentDays(daysBack: Int = 7) = withContext(Dispatchers.IO) {
        if (!hasUsagePermission()) return@withContext

        val today = LocalDate.now()
        for (offset in 0 until daysBack) {
            val date = today.minusDays(offset.toLong())
            syncDate(date)
        }
    }

    suspend fun syncToday() = withContext(Dispatchers.IO) {
        if (!hasUsagePermission()) return@withContext
        syncDate(LocalDate.now())
    }

    suspend fun getTodayMinutesForPackage(packageName: String): Int = withContext(Dispatchers.IO) {
        val existing = usageLogDao.getLogForAppOnDate(packageName, LocalDate.now())
        if (!hasUsagePermission()) return@withContext existing?.totalMinutes ?: 0

        val summaries = queryEventsForDate(LocalDate.now())
        val summary = summaries[packageName]
        if (summary != null) {
            upsertUsageSummary(LocalDate.now(), summary)
            summary.totalMinutes
        } else {
            existing?.totalMinutes ?: 0
        }
    }

    private suspend fun syncDate(date: LocalDate) {
        val summaries = queryEventsForDate(date)
        for (summary in summaries.values) {
            if (summary.totalMinutes > 0 || summary.openCount > 0) {
                upsertUsageSummary(date, summary)
            }
        }
    }

    private suspend fun upsertUsageSummary(date: LocalDate, summary: AppUsageSummary) {
        val existing = usageLogDao.getLogForAppOnDate(summary.packageName, date)
        if (existing != null) {
            usageLogDao.updateLog(
                existing.copy(
                    appName = summary.appName,
                    totalMinutes = maxOf(existing.totalMinutes, summary.totalMinutes),
                    openCount = maxOf(existing.openCount, summary.openCount)
                )
            )
        } else {
            usageLogDao.insertLog(
                UsageLog(
                    packageName = summary.packageName,
                    appName = summary.appName,
                    date = date,
                    totalMinutes = summary.totalMinutes,
                    openCount = summary.openCount,
                    blockedCount = 0
                )
            )
        }
    }

    private fun queryEventsForDate(date: LocalDate): Map<String, AppUsageSummary> {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val startMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDayMs = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = System.currentTimeMillis()
        val endMs = minOf(endOfDayMs, nowMs)
        if (endMs <= startMs) return emptyMap()

        val events = usageStatsManager.queryEvents(startMs, endMs) ?: return emptyMap()
        val event = UsageEvents.Event()
        val rawEvents = ArrayList<UsageStatsCalculator.RawUsageEvent>(256)

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            rawEvents.add(
                UsageStatsCalculator.RawUsageEvent(
                    packageName = pkg,
                    className = event.className,
                    eventType = event.eventType,
                    timestampMs = event.timeStamp
                )
            )
        }

        val calculated = UsageStatsCalculator.calculate(
            events = rawEvents,
            windowEndMs = endMs,
            attributeOpenToWindowEnd = date == LocalDate.now(),
            excludedPackage = context.packageName
        )

        val pm = context.packageManager
        return calculated.mapValues { (pkg, summary) ->
            val label = resolveAppName(pm, pkg)
            AppUsageSummary(
                packageName = pkg,
                appName = label,
                totalMinutes = summary.totalMinutes,
                openCount = summary.openCount
            )
        }
    }

    private fun resolveAppName(pm: PackageManager, packageName: String): String {
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }
}
