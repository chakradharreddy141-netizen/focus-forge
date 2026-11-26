package com.focusforge

import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.BlockedSite
import com.focusforge.domain.model.SiteCategory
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
}
