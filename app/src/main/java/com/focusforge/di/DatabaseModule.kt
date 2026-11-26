package com.focusforge.di

import android.content.Context
import androidx.room.Room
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusForgeDatabase =
        Room.databaseBuilder(
            context,
            FocusForgeDatabase::class.java,
            "focusforge.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()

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
}
