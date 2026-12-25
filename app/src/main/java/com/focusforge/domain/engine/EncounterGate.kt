package com.focusforge.domain.engine

/** Associate queued accessibility snapshots with the wall that consumed them.
 * A second scan can outlive both a slow activity launch and the user's choice. */
internal class EncounterGate {
    private var epoch = 0L
    private var pendingAt: Long? = null
    private var showing = false
    private var owner = 0L

    @Synchronized fun snapshot(now: Long): Long? {
        // Android can silently refuse a background activity start.
        if (!showing && pendingAt?.let { now - it >= 5_000 } == true) release(owner)
        return epoch.takeUnless { showing || pendingAt != null }
    }

    @Synchronized fun claim(scan: Long, now: Long): Long? {
        if (scan != epoch || showing || pendingAt != null) return null
        pendingAt = now
        owner = ++epoch
        return owner
    }

    @Synchronized fun visible(ticket: Long) {
        owner = ticket
        pendingAt = null
        showing = true
        epoch++
    }

    @Synchronized fun release(ticket: Long) {
        if (ticket != owner) return
        pendingAt = null
        showing = false
        epoch++
    }
}
