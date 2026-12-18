package com.focusforge.data.detectors

import android.content.Context
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.model.BlockedSite
import com.focusforge.domain.model.FeatureTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads and caches UI element detection rules from assets/detectors.json
 * (or user-imported custom JSON override), plus browser URL-bar selectors
 * and built-in adult/distraction domain matching.
 */
@Singleton
class ContentDetectorRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: FocusForgePreferences
) {

    data class DetectorRule(
        val feature: FeatureTarget,
        val resourceIds: List<String> = emptyList(),
        val contentDescriptions: List<String> = emptyList(),
        val textPatterns: List<String> = emptyList()
    )

    @Volatile
    private var platformRules: Map<String, List<DetectorRule>> = ContentDetectors.defaultDetectors

    @Volatile
    private var browserUrlBars: Map<String, List<String>> = ContentDetectors.defaultBrowserUrlBars

    @Volatile
    private var instagramDmsSafeIds: List<String> = ContentDetectors.defaultInstagramDmsSafeIds

    @Volatile
    private var loaded = false

    suspend fun ensureLoaded() {
        if (loaded) return
        reload()
    }

    suspend fun reload() {
        val customJson = runCatching { preferences.getSnapshot().customDetectorsJson }.getOrDefault("")
        val assetJson = runCatching {
            context.assets.open("detectors.json").bufferedReader().use { it.readText() }
        }.getOrDefault("")

        val raw = customJson.ifBlank { assetJson }
        if (raw.isNotBlank()) {
            parseJson(raw)
        }
        loaded = true
    }

    private fun parseJson(raw: String) {
        runCatching {
            val root = JSONObject(raw)
            val parsedPlatforms = mutableMapOf<String, List<DetectorRule>>()
            val platformsObj = root.optJSONObject("platforms") ?: JSONObject()

            val keys = platformsObj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val featuresObj = platformsObj.getJSONObject(pkg)
                val list = mutableListOf<DetectorRule>()

                val fKeys = featuresObj.keys()
                while (fKeys.hasNext()) {
                    val fName = fKeys.next()
                    if (fName == "dms_safe_ids" && pkg == "com.instagram.android") {
                        instagramDmsSafeIds = featuresObj.optJSONArray(fName).toStringList()
                        continue
                    }
                    val target = mapFeatureKey(fName) ?: continue
                    val ruleObj = featuresObj.optJSONObject(fName) ?: continue
                    list.add(
                        DetectorRule(
                            feature = target,
                            resourceIds = ruleObj.optJSONArray("resource_ids").toStringList(),
                            contentDescriptions = ruleObj.optJSONArray("content_descriptions").toStringList(),
                            textPatterns = ruleObj.optJSONArray("text_patterns").toStringList()
                        )
                    )
                }
                parsedPlatforms[pkg] = list
            }
            if (parsedPlatforms.isNotEmpty()) {
                platformRules = parsedPlatforms
            }

            val parsedBrowsers = mutableMapOf<String, List<String>>()
            val browsersObj = root.optJSONObject("browsers")
            if (browsersObj != null) {
                val bKeys = browsersObj.keys()
                while (bKeys.hasNext()) {
                    val pkg = bKeys.next()
                    parsedBrowsers[pkg] = browsersObj.optJSONArray(pkg).toStringList()
                }
                if (parsedBrowsers.isNotEmpty()) {
                    browserUrlBars = parsedBrowsers
                }
            }
        }
    }

    fun getDetectors(packageName: String): List<DetectorRule> =
        platformRules[packageName] ?: emptyList()

    fun isSupportedApp(packageName: String): Boolean = platformRules.containsKey(packageName)

    fun getBrowserUrlBarIds(packageName: String): List<String> =
        browserUrlBars[packageName] ?: emptyList()

    fun isSupportedBrowser(packageName: String): Boolean = browserUrlBars.containsKey(packageName)

    fun getInstagramDmsSafeIds(): List<String> = instagramDmsSafeIds

    private fun mapFeatureKey(key: String): FeatureTarget? = when (key.lowercase()) {
        "reels" -> FeatureTarget.REELS
        "shorts" -> FeatureTarget.SHORTS
        "explore" -> FeatureTarget.EXPLORE
        "stories" -> FeatureTarget.STORIES
        "feed" -> FeatureTarget.FEED
        "comments" -> FeatureTarget.COMMENTS
        "recommendations" -> FeatureTarget.RECOMMENDATIONS
        else -> runCatching { FeatureTarget.valueOf(key.uppercase()) }.getOrNull()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
}

/**
 * Pure Kotlin defaults & URL/Study Mode matching helpers (unit-testable without Context).
 */
object ContentDetectors {

    val defaultInstagramDmsSafeIds = listOf(
        "com.instagram.android:id/direct_inbox_tab",
        "com.instagram.android:id/direct_tab",
        "com.instagram.android:id/direct_inbox_list",
        "com.instagram.android:id/direct_thread_recycler_view",
        "com.instagram.android:id/row_thread_composer_edittext",
        "com.instagram.android:id/direct_inbox_search",
        "com.instagram.android:id/inbox_refreshable_thread_list_recyclerview",
        "com.instagram.android:id/reply_bar_edittext",
        "com.instagram.android:id/reply_bar_container_scroll_view"
    )

    val defaultBrowserUrlBars: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
        "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
        "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
        "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view"),
        "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
        "com.opera.browser.beta" to listOf("com.opera.browser.beta:id/url_field", "com.opera.browser:id/url_field"),
        "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
        "com.opera.gx" to listOf("com.opera.gx:id/url_field"),
        "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
        "com.heytap.browser" to listOf("com.heytap.browser:id/url_bar"),
        "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
        "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
        "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput")
    )

    val defaultDetectors: Map<String, List<ContentDetectorRegistry.DetectorRule>> = mapOf(
        "com.instagram.android" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.REELS,
                resourceIds = listOf(
                    "com.instagram.android:id/clips_viewer_view_pager",
                    "com.instagram.android:id/clips_tab"
                ),
                contentDescriptions = listOf("Reels")
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.EXPLORE,
                resourceIds = listOf(
                    "com.instagram.android:id/explore_grid",
                    "com.instagram.android:id/explore_view_pager",
                    "com.instagram.android:id/search_tab"
                ),
                contentDescriptions = listOf("Search and explore", "Explore")
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.STORIES,
                resourceIds = listOf(
                    "com.instagram.android:id/reel_viewer_root",
                    "com.instagram.android:id/stories_viewer_root"
                )
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.FEED,
                resourceIds = listOf("com.instagram.android:id/feed_tab"),
                contentDescriptions = listOf("Home")
            )
        ),
        "com.google.android.youtube" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.SHORTS,
                resourceIds = listOf(
                    "com.google.android.youtube:id/reel_player_page_container",
                    "com.google.android.youtube:id/reel_watch_fragment_root",
                    "com.google.android.youtube:id/reel_recycler",
                    "com.google.android.youtube:id/pivot_bar_tab_shorts"
                ),
                contentDescriptions = listOf("Shorts")
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.EXPLORE,
                resourceIds = listOf("com.google.android.youtube:id/pivot_bar_tab_explore"),
                contentDescriptions = listOf("Explore")
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.RECOMMENDATIONS,
                resourceIds = listOf(
                    "com.google.android.youtube:id/player_view",
                    "com.google.android.youtube:id/watch_player"
                )
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.COMMENTS,
                resourceIds = listOf(
                    "com.google.android.youtube:id/engagement_panel_scrim",
                    "com.google.android.youtube:id/engagement_panel_content"
                )
            )
        ),
        "com.snapchat.android" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.FEED,
                resourceIds = listOf(
                    "com.snapchat.android:id/spotlight_container",
                    "com.snapchat.android:id/opera_viewer"
                ),
                contentDescriptions = listOf("Spotlight", "Discover")
            )
        ),
        "com.twitter.android" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.FEED,
                contentDescriptions = listOf("For you"),
                textPatterns = listOf("For you")
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.EXPLORE,
                contentDescriptions = listOf("Search and Explore", "Explore"),
                textPatterns = listOf("Trending", "Explore")
            )
        ),
        "com.facebook.katana" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.REELS,
                contentDescriptions = listOf(
                    "Reels tab details",
                    "FbShortsComposerAttachmentComponentSpec_STICKER",
                    "FbShortsComposerAttachmentComponentSpec_GIF"
                )
            ),
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.FEED,
                contentDescriptions = listOf("News Feed", "Feed", "Home")
            )
        ),
        "com.reddit.frontpage" to listOf(
            ContentDetectorRegistry.DetectorRule(
                feature = FeatureTarget.FEED,
                contentDescriptions = listOf("Popular", "Watch"),
                textPatterns = listOf("Popular", "Watch")
            )
        )
    )

    // Offline adult/NSFW domain & keyword shield (active only when user enables Adult Shield)
    private val adultShieldKeywords = listOf(
        "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn",
        "onlyfans", "chaturbate", "stripchat", "cam4", "bongacams",
        "rule34", "nhentai", "hanime", "hentai", "brazzers", "spankbang",
        "eporner", "hqporner", "porn", "nsfw"
    )

    data class SiteMatch(
        val matchedPattern: String,
        val site: BlockedSite? = null,
        val isAdultShieldMatch: Boolean = false
    )

    /**
     * Checks if a browser URL/search string matches an active BlockedSite rule
     * or the offline adult shield list, returning the matched rule/keyword metadata.
     */
    fun matchSiteRule(
        rawUrl: String,
        customSites: List<BlockedSite>,
        adultShieldEnabled: Boolean
    ): SiteMatch? {
        val address = SiteAddress.parse(rawUrl)
        val searchable = address?.let { it.host + it.path }
            ?: rawUrl.substringBefore('?').substringBefore('#').trim().lowercase()
        if (searchable.isEmpty()) return null

        val orderedSites = customSites.filter { it.isEnabled }
            .sortedByDescending { it.pattern.trim().length }

        for (site in orderedSites) {
            val pattern = site.pattern.trim()
            val pathOnly = SiteAddress.pathOnlyRule(pattern)
            val matches = when {
                pathOnly != null -> address?.matchesPath(pathOnly) == true
                isSiteKeyword(pattern) -> searchable.contains(pattern, ignoreCase = true)
                else -> {
                    // A legacy pasted URL can include a query or fragment. Never widen
                    // that restriction to every page at the same path.
                    val base = pattern.substringBefore('?').substringBefore('#')
                    val rule = SiteAddress.parseRule(base) ?: continue
                    val suffix = pattern.removePrefix(base)
                    address?.matches(rule) == true && (suffix.isEmpty() ||
                        (address.path == rule.path && rawUrl.trim().let { url ->
                            val start = url.indexOfAny(charArrayOf('?', '#'))
                            start >= 0 && url.substring(start).equals(suffix, ignoreCase = true)
                        }))
                }
            }
            if (matches) return SiteMatch(matchedPattern = site.pattern, site = site)
        }

        if (adultShieldEnabled) {
            for (keyword in adultShieldKeywords) {
                if (searchable.contains(keyword)) {
                    return SiteMatch(matchedPattern = keyword, site = null, isAdultShieldMatch = true)
                }
            }
        }

        return null
    }

    /**
     * Checks if a browser URL/search string matches a user-configured BlockedSite
     * or the offline adult shield list. Returns the matched pattern, or null if allowed.
     */
    fun matchBlockedUrl(
        rawUrl: String,
        customSites: List<BlockedSite>,
        adultShieldEnabled: Boolean
    ): String? = matchSiteRule(rawUrl, customSites, adultShieldEnabled)?.matchedPattern

    /**
     * Evaluates whether YouTube visible window text matches any Study Mode whitelist keyword.
     */
    fun matchesStudyWhitelist(visibleTexts: List<String>, whitelistCsv: String): Boolean {
        val keywords = whitelistCsv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        if (keywords.isEmpty()) return false

        val joined = visibleTexts.joinToString(" ").lowercase()
        return keywords.any { joined.contains(it) }
    }
}
