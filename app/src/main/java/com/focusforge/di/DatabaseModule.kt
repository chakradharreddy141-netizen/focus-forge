package com.focusforge.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusforge.data.db.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE block_rules ADD COLUMN targetSteps INTEGER NOT NULL DEFAULT 15")
            db.execSQL("ALTER TABLE block_rules ADD COLUMN mathOperation TEXT NOT NULL DEFAULT 'ADDITION'")
            db.execSQL("ALTER TABLE block_rules ADD COLUMN mathDifficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
            db.execSQL("ALTER TABLE block_rules ADD COLUMN customSentence TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `behavior_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `eventType` TEXT NOT NULL, `packageName` TEXT NOT NULL, `appName` TEXT NOT NULL, `detail` TEXT NOT NULL, `mood` TEXT, `stepsEarned` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `daily_step_logs` (`date` TEXT NOT NULL, `totalSteps` INTEGER NOT NULL, `challengeSteps` INTEGER NOT NULL, PRIMARY KEY(`date`))"
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `focus_plans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `emoji` TEXT NOT NULL, `isPomodoro` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `startTime` TEXT, `endTime` TEXT, `daysOfWeek` TEXT NOT NULL, `blockMode` TEXT NOT NULL, `blockedPackages` TEXT NOT NULL, `ambientSound` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL)"
            )
        }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN unlockChallenge TEXT NOT NULL DEFAULT 'HOLD'")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN holdDurationSec INTEGER NOT NULL DEFAULT 7")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN targetSteps INTEGER NOT NULL DEFAULT 15")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN mathOperation TEXT NOT NULL DEFAULT 'ADDITION'")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN mathDifficulty TEXT NOT NULL DEFAULT 'MEDIUM'")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN customSentence TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN scheduleStart TEXT")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN scheduleEnd TEXT")
            db.execSQL(
                "ALTER TABLE blocked_sites ADD COLUMN daysOfWeek TEXT NOT NULL DEFAULT 'MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY'"
            )
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN isStrictMode INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN isNuclearMode INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN nuclearExpiresAt INTEGER")
        }
    }

    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `daily_progress_logs` (`date` TEXT NOT NULL, `baseXp` INTEGER NOT NULL DEFAULT 0, `questXp` INTEGER NOT NULL DEFAULT 0, `totalXpEarnedToday` INTEGER NOT NULL DEFAULT 0, `completedQuestIds` TEXT NOT NULL DEFAULT '[]', `offlineQuestNote` TEXT NOT NULL DEFAULT '', `rankTitleAtEnd` TEXT NOT NULL DEFAULT 'Bronze 1', `screenMinutes` INTEGER NOT NULL DEFAULT 0, `steps` INTEGER NOT NULL DEFAULT 0, `resistedCount` INTEGER NOT NULL DEFAULT 0, `unlockedCount` INTEGER NOT NULL DEFAULT 0, `focusMinutes` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`date`))"
            )
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE blocked_sites ADD COLUMN snapBackToSafeUrl INTEGER NOT NULL DEFAULT 0")
        }
    }

    // Usage rows are cumulative snapshots. Preserve the largest observed
    // counters, not the sum of duplicated snapshots.
    internal val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TEMP TABLE merged_usage AS SELECT MIN(id) AS id, packageName, MAX(appName) AS appName, date, MAX(totalMinutes) AS totalMinutes, MAX(openCount) AS openCount, MAX(blockedCount) AS blockedCount FROM usage_logs GROUP BY packageName, date")
            db.execSQL("DELETE FROM usage_logs")
            db.execSQL("INSERT INTO usage_logs (id,packageName,appName,date,totalMinutes,openCount,blockedCount) SELECT id,packageName,appName,date,totalMinutes,openCount,blockedCount FROM merged_usage")
            db.execSQL("DROP TABLE merged_usage")
            db.execSQL("DELETE FROM streak_check_ins WHERE id NOT IN (SELECT MIN(id) FROM streak_check_ins GROUP BY streakId, date)")
            db.execSQL("CREATE UNIQUE INDEX index_usage_logs_packageName_date ON usage_logs(packageName, date)")
            db.execSQL("CREATE UNIQUE INDEX index_streak_check_ins_streakId_date ON streak_check_ins(streakId, date)")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusForgeDatabase =
        Room.databaseBuilder(
            context,
            FocusForgeDatabase::class.java,
            "focusforge.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    @Provides
    fun provideBlockRuleDao(db: FocusForgeDatabase): BlockRuleDao = db.blockRuleDao()

    @Provides
    fun provideBlockedSiteDao(db: FocusForgeDatabase): BlockedSiteDao = db.blockedSiteDao()

    @Provides
    fun provideStreakDao(db: FocusForgeDatabase): StreakDao = db.streakDao()

    @Provides
    fun provideStreakCheckInDao(db: FocusForgeDatabase): StreakCheckInDao = db.streakCheckInDao()

    @Provides
    fun provideUsageLogDao(db: FocusForgeDatabase): UsageLogDao = db.usageLogDao()

    @Provides
    fun provideJournalEntryDao(db: FocusForgeDatabase): JournalEntryDao = db.journalEntryDao()

    @Provides
    fun provideFocusSessionDao(db: FocusForgeDatabase): FocusSessionDao = db.focusSessionDao()

    @Provides
    fun provideBehaviorEventDao(db: FocusForgeDatabase): BehaviorEventDao = db.behaviorEventDao()

    @Provides
    fun provideDailyStepLogDao(db: FocusForgeDatabase): DailyStepLogDao = db.dailyStepLogDao()

    @Provides
    fun provideFocusPlanDao(db: FocusForgeDatabase): FocusPlanDao = db.focusPlanDao()

    @Provides
    fun provideDailyProgressLogDao(db: FocusForgeDatabase): DailyProgressLogDao = db.dailyProgressLogDao()
}
