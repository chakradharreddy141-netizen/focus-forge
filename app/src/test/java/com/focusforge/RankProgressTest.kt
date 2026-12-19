package com.focusforge

import com.focusforge.domain.analytics.RankSystem
import org.junit.Assert.*
import org.junit.Test

class RankProgressTest {
    private fun xp(minutes:Int=0, resisted:Int=0, note:String="") =
        RankSystem.calculateDailyXp(0, 120, resisted, 0, 0, 3, minutes, note)

    @Test fun openingPhoneAndSavingRulesEarnNothing() = assertEquals(0,xp().totalXp)
    @Test fun repeatedTriggersDoNotFarmPoints() = assertEquals(xp(resisted=1),xp(resisted=90))
    @Test fun cumulativeMinutesCountOnce() {
        assertEquals(9,xp(9).totalXp)
        assertEquals(30,xp(10).totalXp)
        assertEquals(80,xp(25).totalXp)
        assertEquals(155,xp(45).totalXp)
        assertEquals(xp(120).totalXp,xp(180).totalXp)
    }
    @Test fun offlineEditsDoNotMultiplyPoints() {
        val first = xp(note="Walk")
        assertEquals(60, first.totalXp)
        assertEquals(first, RankSystem.preserveEarned(xp(note="Walk with a friend"), first.totalXp))
    }
    @Test fun lowerStepReadingsCannotReduceSavedXp() {
        val initial = RankSystem.calculateDailyXp(6000, 0, 0, 0, 0, 0, 25, "")
        val changed = RankSystem.preserveEarned(xp(25), initial.totalXp)
        assertEquals(144, changed.totalXp)
        assertEquals(changed.totalXp, changed.baseXp + changed.questXp)
    }
    @Test fun migratedTotalsAreProtected() = assertEquals(280,RankSystem.preserveEarned(xp(5),280).totalXp)
    @Test fun everyBoundaryIsReachable() {
        RankSystem.RANKS.forEach {
            assertEquals(it, RankSystem.rankForXp(it.minTotalXp).currentRank)
            if(it.level>1) assertEquals(it, RankSystem.rankForXp(it.minTotalXp-1).nextRank)
        }
        assertNull(RankSystem.nextFocusGoal(45))
        assertEquals(25,RankSystem.nextFocusGoal(10))
    }
}
