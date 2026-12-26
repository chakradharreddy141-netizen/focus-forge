package com.focusforge.domain.analytics

import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.model.BlockType

enum class Evidence { UNAVAILABLE, UNTESTED, REDIRECT, SHIELD, CONFIRMED, FAILED }

// A test result is specific to the target, installed app version and saved rule settings.
fun BlockRule.evidenceId(build: Long) = listOf(
    id, packageName, build, blockType, featureTargets.map { it.name }.sorted(),
    scheduleStart, scheduleEnd, daysOfWeek.map { it.value }.sorted(), dailyBudgetMinutes,
    isStrictMode, isNuclearMode, unlockChallenge, createdAt.toEpochMilli()
).joinToString("/")

fun BlockRule.signalKeys(): List<String> =
    if (blockType == BlockType.FEATURE_ONLY) featureTargets.map { "$packageName/${it.name}" }
    else listOf("$packageName/APP")

fun recentEvidence(available: Boolean, now: Long, checkedAt: Long, sentAt: Long, shownAt: Long): Evidence {
    fun valid(at: Long) = at > 0 && at <= now && now - at < 7 * 86_400_000L
    return when {
        !available -> Evidence.UNAVAILABLE
        checkedAt < 0 && valid(-checkedAt) -> Evidence.FAILED
        valid(checkedAt) -> Evidence.CONFIRMED
        valid(shownAt) && shownAt >= sentAt -> Evidence.SHIELD
        valid(sentAt) -> Evidence.REDIRECT
        else -> Evidence.UNTESTED
    }
}