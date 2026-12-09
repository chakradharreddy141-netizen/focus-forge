package com.focusforge.data.usage

/**
 * Pure-Kotlin interval calculator for Android UsageEvents streams.
 * Merges overlapping activity intervals per package, avoids losing duration
 * on consecutive RESUMED events, and closes open intervals when screen locks.
 */
object UsageStatsCalculator {

    const val EVENT_ACTIVITY_RESUMED = 1
    const val EVENT_ACTIVITY_PAUSED = 2
    const val EVENT_SCREEN_NON_INTERACTIVE = 16
    const val EVENT_KEYGUARD_SHOWN = 17
    const val EVENT_ACTIVITY_STOPPED = 23
    const val EVENT_DEVICE_SHUTDOWN = 26

    private const val MAX_SESSION_MS = 8 * 60 * 60 * 1000L
    private const val MAX_UNCLOSED_MS = 2 * 60 * 60 * 1000L

    data class RawUsageEvent(
        val packageName: String,
        val className: String?,
        val eventType: Int,
        val timestampMs: Long
    )

    data class CalculatedUsage(
        val durationMs: Long,
        val openCount: Int
    ) {
        val totalMinutes: Int get() = (durationMs / 60_000L).toInt()
    }

    fun calculate(
        events: List<RawUsageEvent>,
        windowEndMs: Long,
        attributeOpenToWindowEnd: Boolean,
        excludedPackage: String? = null
    ): Map<String, CalculatedUsage> {
        val activeComponents = mutableMapOf<Pair<String, String>, Long>()
        val intervalsByPkg = mutableMapOf<String, MutableList<LongRange>>()
        val opensByPkg = mutableMapOf<String, Int>()

        fun closeComponent(key: Pair<String, String>, endMs: Long, maxSpanMs: Long) {
            val startMs = activeComponents.remove(key) ?: return
            if (endMs > startMs && (endMs - startMs) < maxSpanMs) {
                intervalsByPkg.getOrPut(key.first) { mutableListOf() }.add(startMs..endMs)
            }
        }

        fun closeAllActive(endMs: Long) {
            val snapshot = activeComponents.keys.toList()
            for (key in snapshot) {
                closeComponent(key, endMs, MAX_SESSION_MS)
            }
        }

        for (ev in events) {
            val pkg = ev.packageName
            if (pkg.isBlank() || pkg == excludedPackage) continue

            val compKey = pkg to (ev.className ?: "")
            when (ev.eventType) {
                EVENT_ACTIVITY_RESUMED -> {
                    val alreadyHasActiveComponentForPkg = activeComponents.keys.any { it.first == pkg }
                    if (!alreadyHasActiveComponentForPkg) {
                        opensByPkg[pkg] = (opensByPkg[pkg] ?: 0) + 1
                    }
                    // If the exact same component fires RESUMED again without PAUSED,
                    // commit the accumulated span so no foreground time is discarded.
                    val existingStart = activeComponents[compKey]
                    if (existingStart != null) {
                        if (ev.timestampMs > existingStart && (ev.timestampMs - existingStart) < MAX_SESSION_MS) {
                            intervalsByPkg.getOrPut(pkg) { mutableListOf() }
                                .add(existingStart..ev.timestampMs)
                        }
                    }
                    activeComponents[compKey] = ev.timestampMs
                }

                EVENT_ACTIVITY_PAUSED,
                EVENT_ACTIVITY_STOPPED -> {
                    val hadSpecific = activeComponents.containsKey(compKey)
                    closeComponent(compKey, ev.timestampMs, MAX_SESSION_MS)
                    if (!hadSpecific && ev.className.isNullOrEmpty()) {
                        val pkgKeys = activeComponents.keys.filter { it.first == pkg }
                        for (k in pkgKeys) {
                            closeComponent(k, ev.timestampMs, MAX_SESSION_MS)
                        }
                    } else if (!ev.className.isNullOrEmpty()) {
                        closeComponent(pkg to "", ev.timestampMs, MAX_SESSION_MS)
                    }
                }

                EVENT_SCREEN_NON_INTERACTIVE,
                EVENT_KEYGUARD_SHOWN,
                EVENT_DEVICE_SHUTDOWN -> {
                    closeAllActive(ev.timestampMs)
                }
            }
        }

        if (attributeOpenToWindowEnd) {
            val snapshot = activeComponents.keys.toList()
            for (key in snapshot) {
                closeComponent(key, windowEndMs, MAX_UNCLOSED_MS)
            }
        }

        val allPackages = intervalsByPkg.keys + opensByPkg.keys
        return allPackages.associateWith { pkg ->
            val mergedDuration = mergeDurationMs(intervalsByPkg[pkg].orEmpty())
            CalculatedUsage(
                durationMs = mergedDuration,
                openCount = opensByPkg[pkg] ?: 0
            )
        }
    }

    private fun mergeDurationMs(intervals: List<LongRange>): Long {
        if (intervals.isEmpty()) return 0L
        val sorted = intervals.sortedBy { it.first }
        var total = 0L
        var curStart = sorted[0].first
        var curEnd = sorted[0].last
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.first <= curEnd) {
                if (next.last > curEnd) curEnd = next.last
            } else {
                total += (curEnd - curStart).coerceAtLeast(0L)
                curStart = next.first
                curEnd = next.last
            }
        }
        total += (curEnd - curStart).coerceAtLeast(0L)
        return total
    }
}
