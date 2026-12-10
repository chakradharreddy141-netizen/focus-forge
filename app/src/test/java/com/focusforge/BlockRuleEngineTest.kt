package com.focusforge

import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.BlockedSite
import com.focusforge.domain.model.ChallengeDifficulty
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.domain.model.MathOperation
import com.focusforge.domain.model.SiteCategory
import com.focusforge.domain.model.UnlockChallenge
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class BlockRuleEngineTest {

    @Test
    fun `daytime schedule matches inside window and rejects outside`() {
        val start = LocalTime.of(9, 0)
        val end = LocalTime.of(17, 0)
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)

        assertTrue(BlockRuleEngine.isWithinSchedule(start, end, days, LocalTime.of(12, 30), DayOfWeek.MONDAY))
        assertFalse(BlockRuleEngine.isWithinSchedule(start, end, days, LocalTime.of(8, 59), DayOfWeek.MONDAY))
        assertFalse(BlockRuleEngine.isWithinSchedule(start, end, days, LocalTime.of(12, 30), DayOfWeek.TUESDAY))
    }

    @Test
    fun `overnight schedule wraps across midnight`() {
        val start = LocalTime.of(22, 30)
        val end = LocalTime.of(6, 30)
        val allDays = DayOfWeek.entries.toSet()

        assertTrue(BlockRuleEngine.isWithinSchedule(start, end, allDays, LocalTime.of(23, 45), DayOfWeek.FRIDAY))
        assertTrue(BlockRuleEngine.isWithinSchedule(start, end, allDays, LocalTime.of(3, 15), DayOfWeek.SATURDAY))
        assertFalse(BlockRuleEngine.isWithinSchedule(start, end, allDays, LocalTime.of(14, 0), DayOfWeek.SATURDAY))
    }

    @Test
    fun `bedtime guardian respects overnight schedule`() {
        val settings = FocusForgeSettings(
            bedtimeEnabled = true,
            bedtimeStartHour = 23,
            bedtimeStartMinute = 0,
            bedtimeEndHour = 6,
            bedtimeEndMinute = 30
        )

        assertTrue(BlockRuleEngine.isWithinBedtime(settings, LocalTime.of(23, 30)))
        assertTrue(BlockRuleEngine.isWithinBedtime(settings, LocalTime.of(5, 0)))
        assertFalse(BlockRuleEngine.isWithinBedtime(settings, LocalTime.of(15, 0)))
    }

    @Test
    fun `unlock session manager grants and expires passes cleanly`() {
        val mgr = UnlockSessionManager()
        mgr.grantAppPass("com.instagram.android", durationMinutes = 5)
        assertTrue(mgr.isAppUnlocked("com.instagram.android"))
        assertTrue(mgr.isFeatureUnlocked("com.instagram.android", "REELS"))

        mgr.grantFeaturePass("com.google.android.youtube", "SHORTS", durationMinutes = 5)
        assertTrue(mgr.isFeatureUnlocked("com.google.android.youtube", "SHORTS"))
        assertFalse(mgr.isAppUnlocked("com.google.android.youtube"))

        mgr.revokeAll()
        assertFalse(mgr.isAppUnlocked("com.instagram.android"))
        assertFalse(mgr.isFeatureUnlocked("com.google.android.youtube", "SHORTS"))
    }

    @Test
    fun `url matching catches custom sites and adult shield keywords`() {
        val sites = listOf(
            BlockedSite(pattern = "reddit.com", category = SiteCategory.SOCIAL, isEnabled = true),
            BlockedSite(pattern = "news.ycombinator.com", category = SiteCategory.NEWS_GAMING, isEnabled = false)
        )

        assertEquals("reddit.com", ContentDetectors.matchBlockedUrl("https://www.reddit.com/r/all", sites, adultShieldEnabled = false))
        assertNull(ContentDetectors.matchBlockedUrl("https://news.ycombinator.com", sites, adultShieldEnabled = false))
        assertNotNull(ContentDetectors.matchBlockedUrl("https://example-nsfw-site.test", sites, adultShieldEnabled = true))
        assertNull(ContentDetectors.matchBlockedUrl("https://example-nsfw-site.test", sites, adultShieldEnabled = false))
    }

    @Test
    fun `youtube study whitelist checks keywords case insensitively`() {
        val whitelist = "MIT, lecture, coding, NPTEL"
        assertTrue(ContentDetectors.matchesStudyWhitelist(listOf("MIT 6.006 Algorithms Lecture 1"), whitelist))
        assertFalse(ContentDetectors.matchesStudyWhitelist(listOf("Top 10 Funny Cat Fails"), whitelist))
    }

    @Test
    fun `feature targets include expected platform toggles`() {
        val igDetectors = ContentDetectors.defaultDetectors["com.instagram.android"] ?: emptyList()
        val ytDetectors = ContentDetectors.defaultDetectors["com.google.android.youtube"] ?: emptyList()
        val snapDetectors = ContentDetectors.defaultDetectors["com.snapchat.android"] ?: emptyList()
        val fbDetectors = ContentDetectors.defaultDetectors["com.facebook.katana"] ?: emptyList()

        assertTrue(igDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.REELS })
        assertTrue(igDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.EXPLORE })
        assertTrue(igDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.STORIES })
        assertTrue(ytDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.SHORTS })
        assertTrue(snapDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.FEED && "com.snapchat.android:id/spotlight_container" in it.resourceIds })
        assertTrue(fbDetectors.any { it.feature == com.focusforge.domain.model.FeatureTarget.REELS })
    }

    @Test
    fun `custom website rules preserve custom challenge even with adult shield enabled`() {
        val customSite = BlockedSite(
            pattern = "reddit.com",
            category = SiteCategory.SOCIAL,
            unlockChallenge = UnlockChallenge.MATH,
            mathOperation = MathOperation.MULTIPLICATION,
            mathDifficulty = ChallengeDifficulty.HARD,
            targetSteps = 40
        )
        val settings = FocusForgeSettings(adultSiteShieldEnabled = true)

        val match = ContentDetectors.matchSiteRule("https://www.reddit.com/r/kotlin", listOf(customSite), adultShieldEnabled = true)
        assertNotNull(match)
        assertEquals(customSite, match!!.site)
        assertFalse(match.isAdultShieldMatch)

        val decision = BlockRuleEngine.decisionForSiteMatch(
            browserPackage = "com.android.chrome",
            match = match,
            settings = settings,
            isFocusRunning = false,
            focusMode = FocusBlockMode.FOCUS
        )
        assertEquals(UnlockChallenge.MATH, decision.challenge)
        assertEquals(MathOperation.MULTIPLICATION, decision.mathOperation)
        assertEquals(ChallengeDifficulty.HARD, decision.mathDifficulty)
        assertFalse(decision.isStrict)

        // Meanwhile an unconfigured NSFW domain still falls back to strict Adult Shield block
        val nsfwMatch = ContentDetectors.matchSiteRule("https://example-nsfw-site.test", listOf(customSite), adultShieldEnabled = true)!!
        assertTrue(nsfwMatch.isAdultShieldMatch)
        val nsfwDecision = BlockRuleEngine.decisionForSiteMatch(
            browserPackage = "com.android.chrome",
            match = nsfwMatch,
            settings = settings,
            isFocusRunning = false,
            focusMode = FocusBlockMode.FOCUS
        )
        assertEquals(UnlockChallenge.NONE, nsfwDecision.challenge)
        assertTrue(nsfwDecision.isStrict)
    }

    @Test
    fun `weekday filtered overnight schedule honors anchor day after midnight`() {
        val start = LocalTime.of(22, 0)
        val end = LocalTime.of(6, 0)
        val fridayOnly = setOf(DayOfWeek.FRIDAY)

        // Friday night 23:00 and Saturday 02:00 belong to Friday's overnight schedule
        assertTrue(BlockRuleEngine.isWithinSchedule(start, end, fridayOnly, LocalTime.of(23, 0), DayOfWeek.FRIDAY))
        assertTrue(BlockRuleEngine.isWithinSchedule(start, end, fridayOnly, LocalTime.of(2, 0), DayOfWeek.SATURDAY))
        // Friday 02:00 belonged to Thursday night (inactive) and Saturday 23:00 is Saturday night (inactive)
        assertFalse(BlockRuleEngine.isWithinSchedule(start, end, fridayOnly, LocalTime.of(2, 0), DayOfWeek.FRIDAY))
        assertFalse(BlockRuleEngine.isWithinSchedule(start, end, fridayOnly, LocalTime.of(23, 0), DayOfWeek.SATURDAY))
    }

    @Test
    fun `emergency and dialer packages are always exempted`() {
        assertTrue(BlockRuleEngine.isEmergencyOrDialerPackage("com.google.android.dialer"))
        assertTrue(BlockRuleEngine.isEmergencyOrDialerPackage("com.android.phone"))
        assertTrue(BlockRuleEngine.isEmergencyOrDialerPackage("com.android.server.telecom"))
        assertTrue(BlockRuleEngine.isEmergencyOrDialerPackage("com.samsung.android.dialer"))
        assertFalse(BlockRuleEngine.isEmergencyOrDialerPackage("com.instagram.android"))
    }

    @Test
    fun `browser subpath rules resolve parent safe url and support instant snap back without closing opera`() {
        val operaRedirect = BlockRuleEngine.resolveSafeBrowserRedirect(
            pattern = "m.youtube.com/shorts",
            rawUrl = "https://m.youtube.com/shorts/abc123"
        )
        assertTrue(operaRedirect.isSubPath)
        assertEquals("https://m.youtube.com/", operaRedirect.safeUrl)

        val domainRedirect = BlockRuleEngine.resolveSafeBrowserRedirect(
            pattern = "reddit.com",
            rawUrl = "https://www.reddit.com/r/all"
        )
        assertFalse(domainRedirect.isSubPath)
        assertEquals("https://www.google.com/", domainRedirect.safeUrl)

        val snapSite = BlockedSite(
            pattern = "m.youtube.com/shorts",
            category = SiteCategory.SOCIAL,
            snapBackToSafeUrl = true
        )
        val match = ContentDetectors.matchSiteRule("m.youtube.com/shorts/xyz", listOf(snapSite), adultShieldEnabled = false)!!
        val decision = BlockRuleEngine.decisionForSiteMatch(
            browserPackage = "com.opera.browser",
            match = match,
            settings = FocusForgeSettings(),
            isFocusRunning = false,
            focusMode = FocusBlockMode.FOCUS,
            rawUrl = "m.youtube.com/shorts/xyz"
        )
        assertTrue(decision.instantBackRedirect)
        assertTrue(decision.isSubPathSite)
        assertEquals("https://m.youtube.com/", decision.safeRedirectUrl)
    }
}
