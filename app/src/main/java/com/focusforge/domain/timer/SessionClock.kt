package com.focusforge.domain.timer

/** Active duration only. Wall time is reserved for restoring persisted checkpoints. */
class SessionClock(private val now: () -> Long) {
    private var accumulated = 0L
    private var anchor: Long? = null
    fun restore(activeMs: Long, running: Boolean) {
        accumulated = activeMs.coerceAtLeast(0)
        anchor = if (running) now() else null
    }
    fun elapsed(): Long = accumulated + (anchor?.let { (now() - it).coerceAtLeast(0) } ?: 0L)
    fun pause() = restore(elapsed(), false)
    fun resume() { if (anchor == null) anchor = now() }
}
