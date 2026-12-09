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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusForgeDatabase =
        Room.databaseBuilder(
            context,
            FocusForgeDatabase::class.java,
            "focusforge.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .fallbackToDestructiveMigration(dropAllTables = true)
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
}
