package com.focusforge

import com.focusforge.data.detectors.ContentDetectors
import com.focusforge.data.detectors.SiteAddress
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.model.BlockedSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteMatchingTest {
    private fun match(url: String, vararg rules: String) = ContentDetectors.matchBlockedUrl(
        url, rules.map { BlockedSite(pattern = it) }, adultShieldEnabled = true
    )

    @Test fun hostBoundariesExcludeLookalikesAndEmbeddedDomains() {
        listOf("netflix.com", "box.com", "x.com.example.org", "https://example.org/x.com",
            "https://x.com@example.org/", "search for x.com", "https://a.test/?next=x.com")
            .forEach { assertNull(it, match(it, "x.com")) }
        listOf("x.com", "https://X.COM./", "mobile.x.com:443/home", "HTTPS://a.b.X.com")
            .forEach { assertEquals(it, "x.com", match(it, "x.com")) }
    }

    @Test fun pathRulesOnlyMatchTheNamedPathOrItsChildren() {
        val rule = "youtube.com/shorts"
        listOf("youtube.com/shorts/", "m.youtube.com/shorts?id=1", "youtube.com/shorts/123")
            .forEach { assertEquals(rule, match(it, "youtube.com", rule)) }
        listOf("youtube.com/shortstop", "youtube.com/watch?v=shorts", "youtube.com/#/shorts",
            "youtube.com/shorts/../watch").forEach { assertNull(it, match(it, rule)) }
    }

    @Test fun existingPathOnlyRulesCoverTheSamePathAcrossHosts() {
        assertEquals("/shorts", match("youtube.com/shorts/1", "/shorts"))
        assertEquals("/shorts", match("video.test/shorts", "/shorts"))
        assertNull(match("video.test/shortstop", "/shorts"))
        assertNull(match("video.test/watch?next=/shorts", "/shorts"))
        assertNull(match("video.test/watch", "/"))
    }

    @Test fun keywordsRemainAvailableWithoutReadingQueryStrings() {
        assertEquals("games", match("find games", "games"))
        assertEquals("games", match("example.org/Games/42", "games"))
        assertNull(match("https://search.test/?q=games#nsfw", "games"))
        assertNull(match("https://search.test/?q=nsfw"))
    }

    @Test fun rulesHandlePastedLinksPortsAndInternationalHosts() {
        val full = "HTTPS://Example.org:8443/news/"
        assertEquals(full, match("m.example.org:8443/news/1", full))
        assertNull(match("example.org/news", full))
        assertEquals("bücher.test", match("xn--bcher-kva.test", "bücher.test"))
    }

    @Test fun displayedPathCharactersCannotDisableDomainRules() {
        assertEquals("example.org", match("example.org/50% off [today]", "example.org"))
        assertEquals("example.org/feed", match("example.org//feed//new", "example.org/feed"))
        assertNull(match("example.org/feed%2Fnew", "example.org/feed"))
    }

    @Test fun pastedRuleDoesNotSilentlyWidenToWholeSite() {
        assertNull(SiteAddress.parseRule("https://user@example.org/feed"))
        assertNull(SiteAddress.parseRule("https://example.org/?id=1"))
        assertEquals("/@artist", SiteAddress.parseRule("example.org/@artist")?.path)
        val legacy = "youtube.com/watch?v=abc"
        assertNull(match("youtube.com/watch?v=def", legacy))
        assertNull(match("youtube.com/watch?next=?v=abc", legacy))
        assertEquals(legacy, match("youtube.com/watch?v=abc", legacy))
    }

    @Test fun redirectNeverReusesCredentialsOrAnUnrelatedHost() {
        val rule = "example.org/feed"
        assertEquals("https://m.example.org/", BlockRuleEngine.resolveSafeBrowserRedirect(
            rule, "HTTPS://user@m.example.org/feed?x=1").safeUrl)
        assertEquals("https://example.org/", BlockRuleEngine.resolveSafeBrowserRedirect(
            rule, "other.test/feed").safeUrl)
    }
}
