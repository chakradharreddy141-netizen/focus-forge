package com.focusforge

import com.focusforge.domain.timer.SessionClock
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionClockTest {
    private var time = 0L
    private val clock = SessionClock { time }

    @Test fun pauseDoesNotEarnCredit() {
        clock.resume()
        time = 300000
        clock.pause()
        time += 1200000
        clock.pause()
        assertEquals(300000L, clock.elapsed())
        clock.resume()
        time += 500
        clock.resume()
        assertEquals(300500L, clock.elapsed())
    }

    @Test fun delayedTickAndRestoredPause() {
        clock.restore(5000, false)
        time += 75000
        assertEquals(5000L, clock.elapsed())
        clock.resume()
        time += 3187
        assertEquals(8187L, clock.elapsed())
    }
}
