package com.focusforge.data.db

import androidx.room.TypeConverter
import com.focusforge.domain.model.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class Converters {
    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let { Instant.ofEpochMilli(it) }

    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }

    @TypeConverter
    fun fromLocalTime(value: LocalTime?): String? = value?.toString()

    @TypeConverter
    fun toLocalTime(value: String?): LocalTime? = value?.let { LocalTime.parse(it) }

    @TypeConverter
    fun fromBlockType(value: BlockType): String = value.name

    @TypeConverter
    fun toBlockType(value: String): BlockType = BlockType.valueOf(value)

    @TypeConverter
    fun fromUnlockChallenge(value: UnlockChallenge): String = value.name

    @TypeConverter
    fun toUnlockChallenge(value: String): UnlockChallenge =
        runCatching { UnlockChallenge.valueOf(value) }.getOrDefault(UnlockChallenge.HOLD)

    @TypeConverter
    fun fromFeatureTargets(value: List<FeatureTarget>): String =
        value.joinToString(",") { it.name }

    @TypeConverter
    fun toFeatureTargets(value: String): List<FeatureTarget> =
        if (value.isBlank()) emptyList()
        else value.split(",").mapNotNull { token ->
            runCatching { FeatureTarget.valueOf(token.trim()) }.getOrNull()
        }

    @TypeConverter
    fun fromDaysOfWeek(value: Set<DayOfWeek>): String =
        value.joinToString(",") { it.name }

    @TypeConverter
    fun toDaysOfWeek(value: String): Set<DayOfWeek> =
        if (value.isBlank()) emptySet()
        else value.split(",").mapNotNull { token ->
            runCatching { DayOfWeek.valueOf(token.trim()) }.getOrNull()
        }.toSet()

    @TypeConverter
    fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus = SessionStatus.valueOf(value)

    @TypeConverter
    fun fromFocusType(value: FocusType): String = value.name

    @TypeConverter
    fun toFocusType(value: String): FocusType = FocusType.valueOf(value)

    @TypeConverter
    fun fromJournalMood(value: JournalMood): String = value.name

    @TypeConverter
    fun toJournalMood(value: String): JournalMood = JournalMood.valueOf(value)

    @TypeConverter
    fun fromSiteCategory(value: SiteCategory): String = value.name

    @TypeConverter
    fun toSiteCategory(value: String): SiteCategory =
        runCatching { SiteCategory.valueOf(value) }.getOrDefault(SiteCategory.CUSTOM)

    @TypeConverter
    fun fromMathOperation(value: MathOperation): String = value.name

    @TypeConverter
    fun toMathOperation(value: String): MathOperation =
        runCatching { MathOperation.valueOf(value) }.getOrDefault(MathOperation.ADDITION)

    @TypeConverter
    fun fromChallengeDifficulty(value: ChallengeDifficulty): String = value.name

    @TypeConverter
    fun toChallengeDifficulty(value: String): ChallengeDifficulty =
        runCatching { ChallengeDifficulty.valueOf(value) }.getOrDefault(ChallengeDifficulty.MEDIUM)

    @TypeConverter
    fun fromBehaviorEventType(value: BehaviorEventType): String = value.name

    @TypeConverter
    fun toBehaviorEventType(value: String): BehaviorEventType =
        runCatching { BehaviorEventType.valueOf(value) }.getOrDefault(BehaviorEventType.APP_UNLOCKED)

    @TypeConverter
    fun fromNullableJournalMood(value: JournalMood?): String? = value?.name

    @TypeConverter
    fun toNullableJournalMood(value: String?): JournalMood? =
        value?.let { runCatching { JournalMood.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromFocusBlockMode(value: FocusBlockMode): String = value.name

    @TypeConverter
    fun toFocusBlockMode(value: String): FocusBlockMode =
        runCatching { FocusBlockMode.valueOf(value) }.getOrDefault(FocusBlockMode.FOCUS)

    @TypeConverter
    fun fromStringList(value: List<String>): String =
        org.json.JSONArray(value).toString()

    @TypeConverter
    fun toStringList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(value)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.getOrElse {
            value.split(",").map { it.trim() }.filter { it.isNotBlank() }
        }
    }
}
