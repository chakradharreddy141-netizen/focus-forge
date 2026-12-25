package com.focusforge

import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.engine.platformEdits
import com.focusforge.domain.model.BlockRule
import com.focusforge.domain.model.BlockType
import com.focusforge.domain.model.FeatureTarget
import com.focusforge.domain.model.UnlockChallenge
import com.focusforge.service.SHORTS_VIEW_IDS
import com.focusforge.service.matchesShortsView
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class YouTubeBlockingTest {
    private val youtube = "com.google.android.youtube"
    private val shorts = FeatureTarget.SHORTS
    private val comments = FeatureTarget.COMMENTS
    private val pass = UnlockSessionManager()
    private val feature = BlockRule(1, youtube, "YouTube", BlockType.FEATURE_ONLY, listOf(shorts))
    private val full = BlockRule(2, youtube, "YouTube", BlockType.FULL_APP, holdDurationSec = 7)
    private val budget = full.copy(id = 3, blockType = BlockType.TIME_BUDGET, dailyBudgetMinutes = 15)
    private val now = Instant.parse("2026-12-14T12:00:00Z")

    private suspend fun decision(
        rules: List<BlockRule>,
        detected: Set<FeatureTarget> = emptySet(),
        minutes: Int = 0,
        instant: Boolean = true
    ) = BlockRuleEngine.evaluateRules(
        youtube, rules, detected, FocusForgeSettings(instantFeatureBlock = instant),
        pass, LocalTime.NOON, DayOfWeek.MONDAY, now
    ) { minutes }

    private fun view(id: String, top: Int = 0, bottom: Int = 1000, selected: Boolean = false) =
        matchesShortsView("$youtube:id/$id", top, bottom, 1000, selected)

    @Test fun shortsTabMustBeSelected() {
        assertFalse(view("pivot_bar_tab_shorts", 910))
        assertTrue(view("pivot_bar_tab_shorts", 910, selected = true))
        assertFalse(view("pivot_bar_tab_home", selected = true))
        assertFalse(view("search_edit_text"))
    }

    @Test fun ordinaryShelvesAndOffscreenPlayersDoNotBlockHome() {
        assertFalse(view("reel_recycler", 650, 1500))
        assertFalse(view("reel_recycler", -600, 350))
        assertFalse(view("reel_player_page_container", 1000, 2000))
        assertFalse(view("reel_recycler", 0, 649))
        assertTrue(view("reel_recycler", 0, 650))
    }

    @Test fun deepLinkedPlayersMatchWithoutTabSelection() {
        val configured = ContentDetectors.defaultDetectors.getValue(youtube).single { it.feature == shorts }
        assertEquals(SHORTS_VIEW_IDS, configured.resourceIds.toSet())
        assertTrue(view("reel_player_page_container"))
        assertTrue(view("reel_watch_fragment_root"))
    }

    @Test fun shortsOnlyAllowsHomeSearchAndRegularWatch() = runTest {
        assertNull(decision(listOf(feature)))
        assertNull(decision(listOf(feature), setOf(FeatureTarget.RECOMMENDATIONS, comments)))
        val result = decision(listOf(feature), setOf(shorts))!!
        assertTrue(result.instantBackRedirect)
        assertEquals(shorts, result.featureBlocked)
        assertFalse(decision(listOf(feature), setOf(shorts), instant = false)!!.instantBackRedirect)
    }

    @Test fun fullAppAlwaysOverridesShortsOnHomeAndPlayer() = runTest {
        for (screen in listOf(emptySet(), setOf(shorts), setOf(comments))) {
            val result = decision(listOf(feature, full), screen)!!
            assertNull(result.featureBlocked)
            assertFalse(result.instantBackRedirect)
            assertEquals(7, result.holdDurationSec)
            assertEquals(UnlockChallenge.HOLD, result.challenge)
        }
    }

    @Test fun disabledOrOutOfScheduleFullAppDoesNotMaskShorts() = runTest {
        val rules = listOf(feature, full.copy(isEnabled = false),
            full.copy(scheduleStart = LocalTime.of(18, 0), scheduleEnd = LocalTime.of(22, 0)))
        assertNull(decision(rules))
        assertEquals(shorts, decision(rules, setOf(shorts))!!.featureBlocked)
    }

    @Test fun budgetStillBlocksAfterFullSwitchOff() = runTest {
        val rules = listOf(feature, full.copy(isEnabled = false), budget)
        assertNull(decision(rules, minutes = 14))
        assertNotNull(decision(rules, minutes = 15))
    }

    @Test fun aPassOnOneFeatureCannotHideAnotherBlock() = runTest {
        val group = feature.copy(featureTargets = listOf(comments, shorts))
        pass.grantFeaturePass(youtube, comments.name, 5)
        assertEquals(shorts, decision(listOf(group), linkedSetOf(comments, shorts))!!.featureBlocked)
        assertNotNull(decision(listOf(full)))
    }

    @Test fun reEnablingTakesEffectImmediatelyAndPreservesOtherApps() = runTest {
        pass.grantAppPass(youtube, 5)
        pass.grantFeaturePass(youtube, shorts.name, 5)
        pass.grantAppPass("com.example", 5)
        pass.suppressBriefly(youtube)
        assertNull(decision(listOf(full)))
        pass.revokeAppAccess(youtube)
        assertNotNull(decision(listOf(full)))
        assertNotNull(decision(listOf(feature), setOf(shorts)))
        assertTrue(pass.isAppUnlocked("com.example"))
        assertFalse(pass.isSuppressed(youtube))
    }

    @Test fun fullSwitchPreservesFeatureBudgetAndOtherSavedRules() {
        val older = full.copy(id = 20, holdDurationSec = 43)
        val stored = listOf(feature, budget, full, older)
        assertEquals(listOf(full.copy(isEnabled = false), older.copy(isEnabled = false)),
            platformEdits(stored, full, false))
        assertTrue(platformEdits(stored, full, true)!!.isEmpty())
        assertEquals(listOf(older), platformEdits(listOf(older.copy(isEnabled = false)), full, true))
    }

    @Test fun turningOffShortsRetainsCommentsAndCustomChallenge() {
        val group = feature.copy(featureTargets = listOf(shorts, comments), holdDurationSec = 24)
        val edits = platformEdits(listOf(full, budget, group), feature, false)!!
        assertEquals(group.copy(featureTargets = listOf(comments)), edits.first())
        val saved = edits.last()
        assertFalse(saved.isEnabled)
        assertEquals(listOf(shorts), saved.featureTargets)
        assertEquals(24, platformEdits(edits, feature, true)!!.single().holdDurationSec)
    }

    @Test fun switchingOnShortsDoesNotAlsoEnableDisabledComments() {
        val disabled = feature.copy(featureTargets = listOf(shorts, comments), isEnabled = false)
        val newRule = feature.copy(id = 0)
        assertEquals(listOf(newRule), platformEdits(listOf(disabled), newRule, true))
    }

    @Test fun expiredLockRestoresNormalFullAppPriority() = runTest {
        val expired = feature.copy(isNuclearMode = true, nuclearExpiresAt = now.minusSeconds(1))
        val result = decision(listOf(expired, full), setOf(shorts))!!
        assertNull(result.featureBlocked)
        assertFalse(result.isNuclear)
    }

    @Test fun secondaryLockedRulePreventsPartialChanges() {
        val locked = feature.copy(id = 8, isNuclearMode = true, nuclearExpiresAt = now.plusSeconds(50))
        assertNull(platformEdits(listOf(feature, locked), feature, false, now))
        assertNotNull(platformEdits(listOf(feature, locked), feature, false, now.plusSeconds(51)))
    }

    @Test fun strictRuleBeatsOpenPassAndOrdinaryRule() = runTest {
        pass.grantAppPass(youtube, 5)
        val strict = feature.copy(isStrictMode = true)
        assertNull(decision(listOf(full, strict)))
        assertTrue(decision(listOf(full, strict), setOf(shorts))!!.isStrict)
        assertTrue(decision(listOf(full.copy(isStrictMode = true)))!!.isStrict)
        assertTrue(decision(listOf(budget.copy(isStrictMode = true)), minutes = 15)!!.isStrict)
        assertNull(decision(listOf(budget.copy(isStrictMode = true)), minutes = 14))
    }

    @Test fun ordinaryRuleCannotMaskStrictFeature() = runTest {
        val strict = feature.copy(isStrictMode = true)
        assertTrue(decision(listOf(full, strict), setOf(shorts))!!.isStrict)
        assertFalse(decision(listOf(full, strict))!!.isStrict)
    }

    @Test fun strictRuleOnlyDuringItsHours() = runTest {
        pass.grantAppPass(youtube, 5)
        assertNull(decision(listOf(full.copy(isStrictMode = true, scheduleStart = LocalTime.of(14, 0),
            scheduleEnd = LocalTime.of(17, 0)))))
    }
}
