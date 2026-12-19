package com.focusforge.domain.engine

import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.model.BlockType
import java.time.Instant

/** Rows to upsert for one platform switch. Null means the switch is locked. */
internal fun platformEdits(
    rules: List<BlockRule>,
    target: BlockRule,
    enabled: Boolean,
    now: Instant = Instant.now()
): List<BlockRule>? {
    require(target.blockType == BlockType.FULL_APP || target.blockType == BlockType.FEATURE_ONLY)
    val feature = if (target.blockType == BlockType.FEATURE_ONLY) target.featureTargets.single() else null
    val matching = rules.filter {
        it.packageName == target.packageName && it.blockType == target.blockType &&
            (feature == null || feature in it.featureTargets)
    }
    val active = matching.filter { it.isEnabled }
    if (active.any { it.isNuclearMode && (it.nuclearExpiresAt == null || now.isBefore(it.nuclearExpiresAt)) }) {
        return null
    }
    if (enabled) {
        if (active.isNotEmpty()) return emptyList()
        // Reuse only a dedicated rule. A disabled group may contain unrelated features.
        val saved = matching.firstOrNull { feature == null || it.featureTargets.size == 1 }
        return listOf(saved?.copy(isEnabled = true) ?: target)
    }
    return active.flatMap { rule ->
        if (feature == null || rule.featureTargets.size == 1) {
            listOf(rule.copy(isEnabled = false))
        } else {
            // Keep the other targets active and preserve this feature's challenge for later.
            listOf(
                rule.copy(featureTargets = rule.featureTargets - feature),
                rule.copy(id = 0, featureTargets = listOf(feature), isEnabled = false)
            )
        }
    }
}
