package com.focusforge.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

// --- Enums ---

enum class BlockType {
    FULL_APP,       // Block entire app with unlock challenge
    FEATURE_ONLY,   // Block specific features (Reels, Shorts, Explore, etc.)
    TIME_BUDGET     // Allow app until daily minute limit is reached
}

enum class UnlockChallenge {
    HOLD,           // Hold button for X seconds
    MATH,           // Solve an arithmetic problem
    TYPE_SENTENCE,  // Type a mindfulness sentence
    STEPS,          // Walk X steps using pedometer / accelerometer
    NONE            // Strict block (no unlock)
}

enum class MathOperation {
    ADDITION,
    SUBTRACTION,
    MULTIPLICATION,
    MIXED
}

enum class ChallengeDifficulty {
    EASY,
    MEDIUM,
    HARD
}

enum class BehaviorEventType {
    APP_UNLOCKED,
    URGE_RESISTED,
    BLOCK_ADDED,
    BLOCK_REMOVED,
    BLOCK_ENABLED,
    BLOCK_DISABLED,
    AUTO_REDIRECT
}

enum class FeatureTarget {
    REELS,          // Instagram / Facebook Reels
    SHORTS,         // YouTube Shorts
    EXPLORE,        // Explore / Discovery / Trending tabs
    STORIES,        // Stories & Highlights
    FEED,           // Main infinite feed / Snapchat Spotlight
    COMMENTS,       // Comment sections
    RECOMMENDATIONS // Algorithmic recommendations
}

enum class SessionStatus {
    ACTIVE,
    COMPLETED,
    ABANDONED
}

enum class FocusType {
    POMODORO,
    TIMER,
    STOPWATCH
}

enum class JournalMood {
    BORED,
    STRESSED,
    HABIT,
    INTENTIONAL,
    LONELY,
    PROCRASTINATING
}

enum class SiteCategory {
    ADULT,
    SOCIAL,
    NEWS_GAMING,
    CUSTOM
}

// --- Entities ---

@Entity(tableName = "block_rules")
data class BlockRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val blockType: BlockType,
    val featureTargets: List<FeatureTarget> = emptyList(),
    val unlockChallenge: UnlockChallenge = UnlockChallenge.HOLD,
    val holdDurationSec: Int = 5,
    val targetSteps: Int = 15,
    val mathOperation: MathOperation = MathOperation.ADDITION,
    val mathDifficulty: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
    val customSentence: String = "",
    val dailyBudgetMinutes: Int? = null,
    val scheduleStart: LocalTime? = null,
    val scheduleEnd: LocalTime? = null,
    val daysOfWeek: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val isStrictMode: Boolean = false,
    val isNuclearMode: Boolean = false,
    val nuclearExpiresAt: Instant? = null,
    val isEnabled: Boolean = true,
    val createdAt: Instant = Instant.now()
)

@Entity(tableName = "blocked_sites")
data class BlockedSite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val category: SiteCategory = SiteCategory.CUSTOM,
    val unlockChallenge: UnlockChallenge = UnlockChallenge.HOLD,
    val holdDurationSec: Int = 7,
    val targetSteps: Int = 15,
    val mathOperation: MathOperation = MathOperation.ADDITION,
    val mathDifficulty: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
    val customSentence: String = "",
    val scheduleStart: LocalTime? = null,
    val scheduleEnd: LocalTime? = null,
    val daysOfWeek: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val isStrictMode: Boolean = false,
    val snapBackToSafeUrl: Boolean = false,
    val isNuclearMode: Boolean = false,
    val nuclearExpiresAt: Instant? = null,
    val isEnabled: Boolean = true,
    val createdAt: Instant = Instant.now()
)

@Entity(tableName = "streaks")
data class Streak(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🔥",
    val startDate: LocalDate = LocalDate.now(),
    val currentCount: Int = 0,
    val bestCount: Int = 0,
    val lastCheckIn: LocalDate = LocalDate.now().minusDays(1),
    val isActive: Boolean = true,
    val showOnWallpaper: Boolean = false,
    val createdAt: Instant = Instant.now()
)

@Entity(tableName = "streak_check_ins", indices = [Index(value = ["streakId", "date"], unique = true)])
data class StreakCheckIn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val streakId: Long,
    val date: LocalDate
)

@Entity(tableName = "usage_logs", indices = [Index(value = ["packageName", "date"], unique = true)])
data class UsageLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val date: LocalDate,
    val totalMinutes: Int = 0,
    val openCount: Int = 0,
    val blockedCount: Int = 0
)

@Entity(tableName = "journal_entries")
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val timestamp: Instant = Instant.now(),
    val reason: String,
    val mood: JournalMood
)

@Entity(tableName = "focus_sessions")
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: FocusType = FocusType.POMODORO,
    val durationMinutes: Int = 25,
    val completedMinutes: Int = 0,
    val startedAt: Instant = Instant.now(),
    val status: SessionStatus = SessionStatus.ACTIVE
)

@Entity(tableName = "behavior_events")
data class BehaviorEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: BehaviorEventType,
    val packageName: String,
    val appName: String,
    val detail: String = "",
    val mood: JournalMood? = null,
    val stepsEarned: Int = 0,
    val timestamp: Instant = Instant.now()
)

@Entity(tableName = "daily_step_logs")
data class DailyStepLog(
    @PrimaryKey val date: LocalDate,
    val totalSteps: Int = 0,
    val challengeSteps: Int = 0
)

enum class FocusBlockMode {
    NORMAL,
    FOCUS,
    STRICT
}

enum class AppIntentCategory {
    DISTRACTING,
    NEUTRAL,
    ESSENTIAL
}

@Entity(tableName = "focus_plans")
data class FocusPlan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val emoji: String = "🧘",
    val isPomodoro: Boolean = false,
    val durationMinutes: Int = 30,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val blockMode: FocusBlockMode = FocusBlockMode.FOCUS,
    val blockedPackages: List<String> = emptyList(),
    val ambientSound: String = "NONE",
    val isEnabled: Boolean = true
)

@Entity(tableName = "daily_progress_logs")
data class DailyProgressLog(
    @PrimaryKey val date: LocalDate,
    val baseXp: Int = 0,
    val questXp: Int = 0,
    val totalXpEarnedToday: Int = 0,
    val completedQuestIds: List<String> = emptyList(),
    val offlineQuestNote: String = "",
    val rankTitleAtEnd: String = "Bronze 1",
    val screenMinutes: Int = 0,
    val steps: Int = 0,
    val resistedCount: Int = 0,
    val unlockedCount: Int = 0,
    val focusMinutes: Int = 0
)
