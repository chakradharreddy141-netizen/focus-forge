package com.focusforge.data.usage

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.focusforge.data.db.DailyStepLogDao
import com.focusforge.domain.model.DailyStepLog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads aggregated daily step totals strictly on-device from Android Health Connect
 * (matching Google Fit and connected wearables) and saves the highest trusted count into DailyStepLog.
 */
@Singleton
class HealthConnectStepSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dailyStepLogDao: DailyStepLogDao
) {
    enum class Status {
        AVAILABLE,
        PROVIDER_UPDATE_REQUIRED,
        UNAVAILABLE
    }

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class)
    )

    fun getStatus(): Status {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> Status.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.PROVIDER_UPDATE_REQUIRED
            else -> Status.UNAVAILABLE
        }
    }

    suspend fun hasStepReadPermission(): Boolean = withContext(Dispatchers.IO) {
        if (getStatus() != Status.AVAILABLE) return@withContext false
        runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            requiredPermissions.all { it in granted }
        }.getOrDefault(false)
    }

    suspend fun syncRecentDays(daysBack: Int = 7): Boolean = withContext(Dispatchers.IO) {
        if (getStatus() != Status.AVAILABLE) return@withContext false
        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
            ?: return@withContext false

        val hasPerm = runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            requiredPermissions.all { it in granted }
        }.getOrDefault(false)
        if (!hasPerm) return@withContext false

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val nowInstant = Instant.now()

        for (offset in 0 until daysBack) {
            val date = today.minusDays(offset.toLong())
            val startInstant = date.atStartOfDay(zone).toInstant()
            val endOfDay = date.plusDays(1).atStartOfDay(zone).toInstant()
            val endInstant = if (date == today && nowInstant.isBefore(endOfDay)) nowInstant else endOfDay
            if (!endInstant.isAfter(startInstant)) continue

            val hcSteps = runCatching {
                val result = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant)
                    )
                )
                (result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt().coerceAtLeast(0)
            }.getOrNull() ?: continue

            val existing = dailyStepLogDao.getForDate(date)
            val bestTotal = maxOf(existing?.totalSteps ?: 0, hcSteps, existing?.challengeSteps ?: 0)
            dailyStepLogDao.upsert(
                DailyStepLog(
                    date = date,
                    totalSteps = bestTotal,
                    challengeSteps = existing?.challengeSteps ?: 0
                )
            )
        }
        true
    }
}
