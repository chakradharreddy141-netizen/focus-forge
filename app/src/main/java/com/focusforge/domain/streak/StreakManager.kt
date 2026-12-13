package com.focusforge.domain.streak

import androidx.room.withTransaction
import com.focusforge.data.db.FocusForgeDatabase
import com.focusforge.data.db.StreakCheckInDao
import com.focusforge.data.db.StreakDao
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.StreakCheckIn
import com.focusforge.wallpaper.StreakWallpaperGenerator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages streak check-ins, historical check-in calendar heatmaps,
 * and automatic lock screen wallpaper refreshes.
 */
@Singleton
class StreakManager @Inject constructor(
    private val database: FocusForgeDatabase,
    private val streakDao: StreakDao,
    private val streakCheckInDao: StreakCheckInDao,
    private val wallpaperGenerator: StreakWallpaperGenerator
) {

    suspend fun checkIn(streakId: Long) {
        database.withTransaction {
            val streak = streakDao.getStreakById(streakId) ?: return@withTransaction
            val today = LocalDate.now()

            if (streakCheckInDao.getCheckIn(streakId, today) != null && streak.lastCheckIn == today) {
                return@withTransaction
            }

            val daysSinceLast = ChronoUnit.DAYS.between(streak.lastCheckIn, today)
            val newCount = if (daysSinceLast <= 1L) streak.currentCount + 1 else 1
            val newStart = if (daysSinceLast <= 1L && streak.currentCount > 0) streak.startDate else today

            val updated = streak.copy(
                currentCount = newCount,
                bestCount = maxOf(newCount, streak.bestCount),
                lastCheckIn = today,
                startDate = newStart
            )

            streakDao.updateStreak(updated)
            streakCheckInDao.insertCheckIn(StreakCheckIn(streakId = streakId, date = today))
        }
        wallpaperGenerator.refreshIfAutoEnabled()
    }

    suspend fun resetStreak(streakId: Long) {
        val streak = streakDao.getStreakById(streakId) ?: return
        val today = LocalDate.now()
        streakDao.updateStreak(
            streak.copy(
                currentCount = 0,
                startDate = today,
                lastCheckIn = today.minusDays(1)
            )
        )
        wallpaperGenerator.refreshIfAutoEnabled()
    }

    suspend fun createStreak(
        name: String,
        emoji: String = "🔥",
        showOnWallpaper: Boolean = false
    ): Long {
        val id = streakDao.insertStreak(
            Streak(
                name = name,
                emoji = emoji,
                lastCheckIn = LocalDate.now().minusDays(1),
                showOnWallpaper = showOnWallpaper
            )
        )
        if (showOnWallpaper) {
            wallpaperGenerator.refreshIfAutoEnabled()
        }
        return id
    }

    suspend fun deleteStreak(streak: Streak) {
        streakCheckInDao.deleteAllForStreak(streak.id)
        streakDao.deleteStreak(streak)
    }

    data class ConsistencySummary(
        val rolling30DayCount: Int,
        val totalCheckInDays: Int
    )

    suspend fun getConsistencySummary(streakId: Long): ConsistencySummary {
        val checkIns = streakCheckInDao.getCheckInsForStreakOnce(streakId)
        val today = LocalDate.now()
        val windowStart = today.minusDays(29)
        val distinctDates = checkIns.map { it.date }.toSet()
        val rolling30 = distinctDates.count { !it.isBefore(windowStart) && !it.isAfter(today) }
        return ConsistencySummary(
            rolling30DayCount = rolling30,
            totalCheckInDays = distinctDates.size
        )
    }

    suspend fun getHeatmapData(streak: Streak): Map<LocalDate, Boolean> {
        val checkIns = streakCheckInDao.getCheckInsForStreakOnce(streak.id)
            .map { it.date }
            .toSet()

        val data = mutableMapOf<LocalDate, Boolean>()
        val today = LocalDate.now()
        val monthStart = today.withDayOfMonth(1)
        var d = monthStart
        while (!d.isAfter(today)) {
            data[d] = d in checkIns
            d = d.plusDays(1)
        }
        return data
    }
}
