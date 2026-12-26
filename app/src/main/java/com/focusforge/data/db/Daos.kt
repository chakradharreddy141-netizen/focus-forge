package com.focusforge.data.db

import androidx.room.*
import com.focusforge.domain.engine.platformEdits
import com.focusforge.domain.model.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface BlockRuleDao {
    @Transaction
    suspend fun applyProfile(selected: List<BlockRule>, profile: com.focusforge.domain.engine.RuleSchedule): Boolean {
        val edits = com.focusforge.domain.engine.scheduleEdits(
            selected, getAllRulesOnce(), profile, java.time.Instant.now()
        ) ?: return false
        for (rule in edits) updateRule(rule)
        return true
    }

    @Query("SELECT * FROM block_rules WHERE packageName = :pkg ORDER BY createdAt DESC, id DESC")
    suspend fun getSavedRules(pkg: String): List<BlockRule>

    @Transaction
    suspend fun setPlatformRule(target: BlockRule, enabled: Boolean): Boolean {
        val edits = platformEdits(getSavedRules(target.packageName), target, enabled) ?: return false
        for (rule in edits) {
            if (rule.id == 0L) insertRule(rule) else updateRule(rule)
        }
        return true
    }

    @Query("SELECT * FROM block_rules ORDER BY createdAt DESC")
    fun getAllRules(): Flow<List<BlockRule>>

    @Query("SELECT * FROM block_rules ORDER BY createdAt DESC")
    suspend fun getAllRulesOnce(): List<BlockRule>

    @Query("SELECT * FROM block_rules WHERE isEnabled = 1")
    fun getEnabledRules(): Flow<List<BlockRule>>

    @Query("SELECT * FROM block_rules WHERE isEnabled = 1")
    suspend fun getEnabledRulesOnce(): List<BlockRule>

    @Query("SELECT * FROM block_rules WHERE packageName = :packageName AND isEnabled = 1")
    suspend fun getRulesForPackage(packageName: String): List<BlockRule>

    @Query("SELECT * FROM block_rules WHERE id = :id")
    suspend fun getRuleById(id: Long): BlockRule?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: BlockRule): Long

    @Update
    suspend fun updateRule(rule: BlockRule)

    @Delete
    suspend fun deleteRule(rule: BlockRule)

    @Query("DELETE FROM block_rules WHERE id = :id")
    suspend fun deleteRuleById(id: Long)
}

@Dao
interface BlockedSiteDao {
    @Query("SELECT * FROM blocked_sites ORDER BY createdAt DESC")
    fun getAllSites(): Flow<List<BlockedSite>>

    @Query("SELECT * FROM blocked_sites WHERE isEnabled = 1")
    suspend fun getEnabledSitesOnce(): List<BlockedSite>

    @Query("SELECT * FROM blocked_sites ORDER BY createdAt DESC")
    suspend fun getAllSitesOnce(): List<BlockedSite>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSite(site: BlockedSite): Long

    @Update
    suspend fun updateSite(site: BlockedSite)

    @Delete
    suspend fun deleteSite(site: BlockedSite)
}

@Dao
interface StreakDao {
    @Query("SELECT * FROM streaks ORDER BY createdAt DESC")
    fun getAllStreaks(): Flow<List<Streak>>

    @Query("SELECT * FROM streaks ORDER BY createdAt DESC")
    suspend fun getAllStreaksOnce(): List<Streak>

    @Query("SELECT * FROM streaks WHERE isActive = 1")
    fun getActiveStreaks(): Flow<List<Streak>>

    @Query("SELECT * FROM streaks WHERE showOnWallpaper = 1")
    suspend fun getWallpaperStreaks(): List<Streak>

    @Query("SELECT * FROM streaks WHERE id = :id")
    suspend fun getStreakById(id: Long): Streak?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStreak(streak: Streak): Long

    @Update
    suspend fun updateStreak(streak: Streak)

    @Delete
    suspend fun deleteStreak(streak: Streak)
}

@Dao
interface StreakCheckInDao {
    @Query("SELECT * FROM streak_check_ins WHERE streakId = :streakId ORDER BY date DESC")
    fun getCheckInsForStreak(streakId: Long): Flow<List<StreakCheckIn>>

    @Query("SELECT * FROM streak_check_ins WHERE streakId = :streakId")
    suspend fun getCheckInsForStreakOnce(streakId: Long): List<StreakCheckIn>

    @Query("SELECT * FROM streak_check_ins WHERE streakId = :streakId AND date = :date LIMIT 1")
    suspend fun getCheckIn(streakId: Long, date: LocalDate): StreakCheckIn?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCheckIn(checkIn: StreakCheckIn): Long

    @Query("DELETE FROM streak_check_ins WHERE streakId = :streakId")
    suspend fun deleteAllForStreak(streakId: Long)
}

@Dao
interface UsageLogDao {
    @Query("SELECT * FROM usage_logs WHERE date = :date ORDER BY totalMinutes DESC")
    fun getLogsForDate(date: LocalDate): Flow<List<UsageLog>>

    @Query("SELECT * FROM usage_logs WHERE date BETWEEN :start AND :end ORDER BY date DESC, totalMinutes DESC")
    fun getLogsForRange(start: LocalDate, end: LocalDate): Flow<List<UsageLog>>

    @Query("SELECT SUM(totalMinutes) FROM usage_logs WHERE date = :date")
    suspend fun getTotalMinutesForDate(date: LocalDate): Int?

    @Query("SELECT SUM(blockedCount) FROM usage_logs WHERE date = :date")
    suspend fun getTotalBlockedForDate(date: LocalDate): Int?

    @Query("SELECT * FROM usage_logs WHERE packageName = :packageName AND date = :date LIMIT 1")
    suspend fun getLogForAppOnDate(packageName: String, date: LocalDate): UsageLog?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLog(log: UsageLog): Long

    @Query("UPDATE usage_logs SET blockedCount = blockedCount + 1 WHERE packageName = :pkg AND date = :day")
    suspend fun incrementBlocked(pkg: String, day: LocalDate)

    @Query("UPDATE usage_logs SET appName = :label, totalMinutes = MAX(totalMinutes, :minutes), openCount = MAX(openCount, :opens) WHERE packageName = :pkg AND date = :day")
    suspend fun mergeSnapshot(pkg: String, day: LocalDate, label: String, minutes: Int, opens: Int)

    @Transaction
    suspend fun recordBlock(pkg: String, label: String, day: LocalDate) {
        insertLog(UsageLog(packageName = pkg, appName = label, date = day))
        incrementBlocked(pkg, day)
    }

    @Transaction
    suspend fun recordUsage(log: UsageLog): Int {
        if (insertLog(log) != -1L) return log.totalMinutes
        mergeSnapshot(log.packageName, log.date, log.appName, log.totalMinutes, log.openCount)
        return checkNotNull(getLogForAppOnDate(log.packageName, log.date)).totalMinutes
    }
}

@Dao
interface JournalEntryDao {
    @Query("SELECT * FROM journal_entries ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentEntries(limit: Int = 100): Flow<List<JournalEntry>>

    @Insert
    suspend fun insertEntry(entry: JournalEntry): Long

    @Delete
    suspend fun deleteEntry(entry: JournalEntry)
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC")
    fun getAllSessions(): Flow<List<FocusSession>>

    @Query("SELECT * FROM focus_sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): FocusSession?

    @Insert
    suspend fun insertSession(session: FocusSession): Long

    @Update
    suspend fun updateSession(session: FocusSession)
}

@Dao
interface BehaviorEventDao {
    @Query("SELECT timestamp FROM behavior_events WHERE eventType = 'URGE_RESISTED'")
    fun exitTimes(): Flow<List<Long>>

    @Query("SELECT * FROM behavior_events WHERE timestamp >= :sinceEpochMs ORDER BY timestamp DESC")
    fun getEventsSince(sinceEpochMs: Long): Flow<List<BehaviorEvent>>

    @Query("SELECT * FROM behavior_events ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentEvents(limit: Int = 200): Flow<List<BehaviorEvent>>

    @Insert
    suspend fun insertEvent(event: BehaviorEvent): Long
}

@Dao
interface DailyStepLogDao {
    @Query("SELECT * FROM daily_step_logs WHERE date = :date LIMIT 1")
    fun observeForDate(date: LocalDate): Flow<DailyStepLog?>

    @Query("SELECT * FROM daily_step_logs WHERE date = :date LIMIT 1")
    suspend fun getForDate(date: LocalDate): DailyStepLog?

    @Query("SELECT * FROM daily_step_logs WHERE date BETWEEN :start AND :end ORDER BY date DESC")
    fun getLogsForRange(start: LocalDate, end: LocalDate): Flow<List<DailyStepLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DailyStepLog)
}

@Dao
interface FocusPlanDao {
    @Query("SELECT * FROM focus_plans ORDER BY id DESC")
    fun getAllPlans(): Flow<List<FocusPlan>>

    @Query("SELECT * FROM focus_plans ORDER BY id DESC")
    suspend fun getAllPlansOnce(): List<FocusPlan>

    @Query("SELECT * FROM focus_plans WHERE isEnabled = 1 ORDER BY id DESC")
    suspend fun getEnabledPlansOnce(): List<FocusPlan>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: FocusPlan): Long

    @Update
    suspend fun updatePlan(plan: FocusPlan)

    @Delete
    suspend fun deletePlan(plan: FocusPlan)
}

@Dao
interface DailyProgressLogDao {
    @Query("SELECT timestamp, eventType FROM behavior_events WHERE timestamp >= :since AND eventType IN ('URGE_RESISTED','APP_UNLOCKED')")
    suspend fun choicesSince(since: Long): List<com.focusforge.domain.analytics.LedgerChoice>

    @Query("SELECT * FROM focus_sessions WHERE status = 'COMPLETED' AND startedAt >= :since")
    suspend fun finishedSince(since: Long): List<FocusSession>

    @Query("SELECT * FROM daily_step_logs WHERE date >= :since")
    suspend fun stepsSince(since: LocalDate): List<DailyStepLog>

    @Insert
    suspend fun saveChoice(choice: BehaviorEvent)

    @Update
    suspend fun saveSession(session: FocusSession)

    @Transaction
    suspend fun recordChoice(choice: BehaviorEvent) {
        saveChoice(choice)
        val zone = java.time.ZoneId.systemDefault()
        reconcile(choice.timestamp.atZone(zone).toLocalDate())
    }

    @Transaction
    suspend fun finishSession(session: FocusSession) {
        saveSession(session)
        if (session.status == SessionStatus.COMPLETED)
            reconcile(session.startedAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate())
    }

    @Transaction
    suspend fun reconcile(from: LocalDate?) {
        val zone = java.time.ZoneId.systemDefault()
        val day = java.time.LocalDate.now(zone)
        val since = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
        val updates = com.focusforge.domain.analytics.reconcileDays(
            day, zone, getAllLogsAscOnce(), choicesSince(since), finishedSince(since),
            stepsSince(from ?: LocalDate.of(1970, 1, 1)), from ?: LocalDate.MIN
        )
        for (update in updates) upsert(update)
    }

    @Transaction
    suspend fun settlePlans(days: List<LocalDate>) {
        val token = com.focusforge.domain.analytics.RankSystem.QUEST_PLAN
        val pending = days.distinct().sorted().filter { it <= LocalDate.now() }
        var first: LocalDate? = null
        for (date in pending) {
            val record = getForDate(date) ?: DailyProgressLog(date)
            if (token in record.completedQuestIds) continue
            if (first == null) first = date
            upsert(record.copy(completedQuestIds = record.completedQuestIds + token))
        }
        if (first != null) reconcile(first)
    }

    @Transaction
    suspend fun saveOfflineNote(date: LocalDate, note: String) {
        upsert((getForDate(date) ?: DailyProgressLog(date)).copy(offlineQuestNote = note))
        reconcile(date)
    }

    @Transaction
    suspend fun recordProgress(log: DailyProgressLog, editingNote: Boolean = false) {
        val previous = getForDate(log.date)
        if (previous == log) return
        if (previous != null && !editingNote &&
            (previous.offlineQuestNote != log.offlineQuestNote || previous.totalXpEarnedToday >= log.totalXpEarnedToday)
        ) return
        val keep = maxOf(previous?.totalXpEarnedToday ?: 0, log.totalXpEarnedToday)
        upsert(log.copy(totalXpEarnedToday = keep, baseXp = keep - log.questXp,
            resistedCount = maxOf(previous?.resistedCount ?: 0, log.resistedCount),
            unlockedCount = maxOf(previous?.unlockedCount ?: 0, log.unlockedCount),
            completedQuestIds = (previous?.completedQuestIds.orEmpty() + log.completedQuestIds).distinct()))
    }

    @Query("SELECT * FROM daily_progress_logs ORDER BY date DESC")
    fun getAllLogs(): Flow<List<DailyProgressLog>>

    @Query("SELECT * FROM daily_progress_logs ORDER BY date ASC")
    suspend fun getAllLogsAscOnce(): List<DailyProgressLog>

    @Query("SELECT * FROM daily_progress_logs WHERE date = :date LIMIT 1")
    suspend fun getForDate(date: LocalDate): DailyProgressLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DailyProgressLog)
}
