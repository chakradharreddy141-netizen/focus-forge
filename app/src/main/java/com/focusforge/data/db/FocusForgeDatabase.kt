package com.focusforge.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.focusforge.domain.model.*

@Database(
    entities = [
        BlockRule::class,
        BlockedSite::class,
        Streak::class,
        StreakCheckIn::class,
        UsageLog::class,
        JournalEntry::class,
        FocusSession::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class FocusForgeDatabase : RoomDatabase() {
    abstract fun blockRuleDao(): BlockRuleDao
    abstract fun blockedSiteDao(): BlockedSiteDao
    abstract fun streakDao(): StreakDao
    abstract fun streakCheckInDao(): StreakCheckInDao
    abstract fun usageLogDao(): UsageLogDao
    abstract fun journalEntryDao(): JournalEntryDao
    abstract fun focusSessionDao(): FocusSessionDao
}
