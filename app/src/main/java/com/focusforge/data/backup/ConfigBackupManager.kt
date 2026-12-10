package com.focusforge.data.backup

import androidx.room.withTransaction
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.data.db.FocusForgeDatabase
import com.focusforge.data.db.FocusPlanDao
import com.focusforge.data.db.StreakDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.WallpaperTemplate
import com.focusforge.domain.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure JSON config export/import using Android's built-in org.json APIs.
 * Exports rules, blocked sites, streaks, focus plans, and app settings (excludes private journal/usage logs).
 */
@Singleton
class ConfigBackupManager @Inject constructor(
    private val database: FocusForgeDatabase,
    private val blockRuleDao: BlockRuleDao,
    private val blockedSiteDao: BlockedSiteDao,
    private val streakDao: StreakDao,
    private val focusPlanDao: FocusPlanDao,
    private val preferences: FocusForgePreferences
) {

    suspend fun exportToJson(): String {
        val rules = blockRuleDao.getAllRulesOnce()
        val sites = blockedSiteDao.getAllSitesOnce()
        val streaks = streakDao.getAllStreaksOnce()
        val plans = focusPlanDao.getAllPlansOnce()
        val prefs = preferences.getSnapshot()

        return serializeToJson(rules, sites, streaks, prefs, plans)
    }

    suspend fun importFromJson(jsonString: String): ImportSummary {
        val root = JSONObject(jsonString)

        val parsedPlans = buildList {
            val plansArr = root.optJSONArray("focus_plans") ?: JSONArray()
            for (i in 0 until plansArr.length()) {
                val obj = plansArr.getJSONObject(i)
                val title = obj.optString("title", "Focus Session").trim()
                if (title.isEmpty()) continue
                val daysArr = obj.optJSONArray("days_of_week") ?: JSONArray()
                val days = buildSet {
                    for (j in 0 until daysArr.length()) {
                        runCatching { DayOfWeek.valueOf(daysArr.getString(j)) }.getOrNull()?.let(::add)
                    }
                }
                val pkgsArr = obj.optJSONArray("blocked_packages") ?: JSONArray()
                val pkgs = buildList {
                    for (j in 0 until pkgsArr.length()) {
                        pkgsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                add(
                    FocusPlan(
                        title = title,
                        emoji = obj.optString("emoji", "🧘"),
                        isPomodoro = obj.optBoolean("is_pomodoro", false),
                        durationMinutes = obj.optInt("duration_minutes", 30).coerceIn(1, 240),
                        startTime = if (obj.has("start_time")) runCatching { LocalTime.parse(obj.getString("start_time")) }.getOrNull() else null,
                        endTime = if (obj.has("end_time")) runCatching { LocalTime.parse(obj.getString("end_time")) }.getOrNull() else null,
                        daysOfWeek = days,
                        blockMode = runCatching { FocusBlockMode.valueOf(obj.optString("block_mode", "FOCUS")) }
                            .getOrDefault(FocusBlockMode.FOCUS),
                        blockedPackages = pkgs,
                        ambientSound = obj.optString("ambient_sound", "NONE"),
                        isEnabled = obj.optBoolean("is_enabled", true)
                    )
                )
            }
        }

        val parsedRules = buildList {
            val rulesArr = root.optJSONArray("block_rules") ?: JSONArray()
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.getJSONObject(i)
                val rule = parseRule(obj)
                if (rule.packageName.isNotBlank()) add(rule)
            }
        }

        val parsedSites = buildList {
            val sitesArr = root.optJSONArray("blocked_sites") ?: JSONArray()
            for (i in 0 until sitesArr.length()) {
                val obj = sitesArr.getJSONObject(i)
                val pattern = obj.getString("pattern").trim()
                if (pattern.isEmpty()) continue
                val daysArr = obj.optJSONArray("days_of_week")
                val days = if (daysArr == null) {
                    DayOfWeek.entries.toSet()
                } else {
                    buildSet {
                        for (j in 0 until daysArr.length()) {
                            runCatching { DayOfWeek.valueOf(daysArr.getString(j)) }.getOrNull()?.let(::add)
                        }
                    }
                }
                add(
                    BlockedSite(
                        pattern = pattern,
                        category = runCatching { SiteCategory.valueOf(obj.optString("category", "CUSTOM")) }
                            .getOrDefault(SiteCategory.CUSTOM),
                        unlockChallenge = runCatching { UnlockChallenge.valueOf(obj.optString("unlock_challenge", "HOLD")) }
                            .getOrDefault(UnlockChallenge.HOLD),
                        holdDurationSec = obj.optInt("hold_duration_sec", 7).coerceIn(3, 120),
                        targetSteps = obj.optInt("target_steps", 15).coerceIn(5, 200),
                        mathOperation = runCatching { MathOperation.valueOf(obj.optString("math_operation", "ADDITION")) }
                            .getOrDefault(MathOperation.ADDITION),
                        mathDifficulty = runCatching { ChallengeDifficulty.valueOf(obj.optString("math_difficulty", "MEDIUM")) }
                            .getOrDefault(ChallengeDifficulty.MEDIUM),
                        customSentence = obj.optString("custom_sentence", ""),
                        scheduleStart = if (obj.has("schedule_start")) runCatching { LocalTime.parse(obj.getString("schedule_start")) }.getOrNull() else null,
                        scheduleEnd = if (obj.has("schedule_end")) runCatching { LocalTime.parse(obj.getString("schedule_end")) }.getOrNull() else null,
                        daysOfWeek = days.ifEmpty { DayOfWeek.entries.toSet() },
                        isStrictMode = obj.optBoolean("is_strict_mode", false),
                        snapBackToSafeUrl = obj.optBoolean("snap_back_safe_url", false),
                        isEnabled = obj.optBoolean("is_enabled", true)
                    )
                )
            }
        }

        val parsedStreaks = buildList {
            val streaksArr = root.optJSONArray("streaks") ?: JSONArray()
            for (i in 0 until streaksArr.length()) {
                val obj = streaksArr.getJSONObject(i)
                val name = obj.getString("name").trim()
                if (name.isEmpty()) continue
                add(
                    Streak(
                        name = name,
                        emoji = obj.optString("emoji", "🔥"),
                        startDate = runCatching { LocalDate.parse(obj.getString("start_date")) }
                            .getOrDefault(LocalDate.now()),
                        currentCount = obj.optInt("current_count", 0).coerceAtLeast(0),
                        bestCount = obj.optInt("best_count", 0).coerceAtLeast(0),
                        lastCheckIn = runCatching { LocalDate.parse(obj.getString("last_check_in")) }
                            .getOrDefault(LocalDate.now().minusDays(1)),
                        isActive = obj.optBoolean("is_active", true),
                        showOnWallpaper = obj.optBoolean("show_on_wallpaper", false)
                    )
                )
            }
        }

        val settingsObj = root.optJSONObject("settings")

        var importedRules = 0
        var importedSites = 0
        var importedStreaks = 0
        var importedPlans = 0

        database.withTransaction {
            val existingPlans = focusPlanDao.getAllPlansOnce().associateBy { it.title.lowercase() }
            for (plan in parsedPlans) {
                val existing = existingPlans[plan.title.lowercase()]
                focusPlanDao.insertPlan(if (existing != null) plan.copy(id = existing.id) else plan)
                importedPlans++
            }

            val existingRules = blockRuleDao.getAllRulesOnce()
            for (rule in parsedRules) {
                val match = existingRules.firstOrNull {
                    it.packageName == rule.packageName &&
                        it.blockType == rule.blockType &&
                        it.featureTargets.toSet() == rule.featureTargets.toSet()
                }
                blockRuleDao.insertRule(if (match != null) rule.copy(id = match.id) else rule)
                importedRules++
            }

            val existingSites = blockedSiteDao.getAllSitesOnce().associateBy { it.pattern.lowercase() }
            for (site in parsedSites) {
                val existing = existingSites[site.pattern.lowercase()]
                blockedSiteDao.insertSite(if (existing != null) site.copy(id = existing.id) else site)
                importedSites++
            }

            val existingStreaks = streakDao.getAllStreaksOnce().associateBy { it.name.lowercase() }
            for (streak in parsedStreaks) {
                val existing = existingStreaks[streak.name.lowercase()]
                streakDao.insertStreak(if (existing != null) streak.copy(id = existing.id) else streak)
                importedStreaks++
            }
        }

        settingsObj?.let { s ->
            preferences.setAmoledDarkMode(s.optBoolean("amoled_dark", true))
            preferences.setDynamicColors(s.optBoolean("dynamic_colors", false))
            preferences.setUnlockGraceMinutes(s.optInt("unlock_grace_minutes", 5))
            preferences.setAskJournalOnUnlock(s.optBoolean("ask_journal_on_unlock", true))
            preferences.setFocusBlockDistractions(s.optBoolean("focus_block_distractions", true))
            preferences.setInstagramDmsOnly(s.optBoolean("instagram_dms_only", false))
            preferences.setYoutubeStudyMode(s.optBoolean("youtube_study_mode", false))
            preferences.setYoutubeAutoSkipAds(s.optBoolean("youtube_auto_skip_ads", false))
            preferences.setAnalysisCadenceDaily(s.optBoolean("analysis_cadence_daily", true))
            if (s.has("youtube_whitelist")) {
                preferences.setYoutubeWhitelistKeywords(s.getString("youtube_whitelist"))
            }
            preferences.setAdultSiteShield(s.optBoolean("adult_site_shield", false))
            preferences.setBedtimeEnabled(s.optBoolean("bedtime_enabled", false))
            preferences.setBedtimeSchedule(
                s.optInt("bedtime_start_hour", 23),
                s.optInt("bedtime_start_minute", 0),
                s.optInt("bedtime_end_hour", 6),
                s.optInt("bedtime_end_minute", 30)
            )
            runCatching { WallpaperTemplate.valueOf(s.optString("wallpaper_template", "TEAL_FORGE")) }
                .getOrNull()?.let { preferences.setWallpaperTemplate(it) }
        }

        return ImportSummary(
            rulesCount = importedRules,
            sitesCount = importedSites,
            streaksCount = importedStreaks,
            plansCount = importedPlans
        )
    }

    data class ImportSummary(
        val rulesCount: Int,
        val sitesCount: Int,
        val streaksCount: Int,
        val plansCount: Int = 0
    )

    companion object {
        fun serializeToJson(
            rules: List<BlockRule>,
            sites: List<BlockedSite>,
            streaks: List<Streak>,
            prefs: com.focusforge.data.prefs.FocusForgeSettings,
            plans: List<FocusPlan> = emptyList()
        ): String {
            val root = JSONObject()
            root.put("schema_version", 1)
            root.put("exported_at", Instant.now().toString())

            val rulesArr = JSONArray()
            for (r in rules) {
                rulesArr.put(JSONObject().apply {
                    put("package_name", r.packageName)
                    put("app_name", r.appName)
                    put("block_type", r.blockType.name)
                    put("feature_targets", JSONArray(r.featureTargets.map { it.name }))
                    put("unlock_challenge", r.unlockChallenge.name)
                    put("hold_duration_sec", r.holdDurationSec)
                    put("target_steps", r.targetSteps)
                    put("math_operation", r.mathOperation.name)
                    put("math_difficulty", r.mathDifficulty.name)
                    put("custom_sentence", r.customSentence)
                    if (r.dailyBudgetMinutes != null) put("daily_budget_minutes", r.dailyBudgetMinutes)
                    if (r.scheduleStart != null) put("schedule_start", r.scheduleStart.toString())
                    if (r.scheduleEnd != null) put("schedule_end", r.scheduleEnd.toString())
                    put("days_of_week", JSONArray(r.daysOfWeek.map { it.name }))
                    put("is_strict_mode", r.isStrictMode)
                    put("is_enabled", r.isEnabled)
                })
            }
            root.put("block_rules", rulesArr)

            val sitesArr = JSONArray()
            for (s in sites) {
                sitesArr.put(JSONObject().apply {
                    put("pattern", s.pattern)
                    put("category", s.category.name)
                    put("unlock_challenge", s.unlockChallenge.name)
                    put("hold_duration_sec", s.holdDurationSec)
                    put("target_steps", s.targetSteps)
                    put("math_operation", s.mathOperation.name)
                    put("math_difficulty", s.mathDifficulty.name)
                    put("custom_sentence", s.customSentence)
                    if (s.scheduleStart != null) put("schedule_start", s.scheduleStart.toString())
                    if (s.scheduleEnd != null) put("schedule_end", s.scheduleEnd.toString())
                    put("days_of_week", JSONArray(s.daysOfWeek.map { it.name }))
                    put("is_strict_mode", s.isStrictMode)
                    put("snap_back_safe_url", s.snapBackToSafeUrl)
                    put("is_enabled", s.isEnabled)
                })
            }
            root.put("blocked_sites", sitesArr)

            val streaksArr = JSONArray()
            for (st in streaks) {
                streaksArr.put(JSONObject().apply {
                    put("name", st.name)
                    put("emoji", st.emoji)
                    put("start_date", st.startDate.toString())
                    put("current_count", st.currentCount)
                    put("best_count", st.bestCount)
                    put("last_check_in", st.lastCheckIn.toString())
                    put("is_active", st.isActive)
                    put("show_on_wallpaper", st.showOnWallpaper)
                })
            }
            root.put("streaks", streaksArr)

            val plansArr = JSONArray()
            for (p in plans) {
                plansArr.put(JSONObject().apply {
                    put("title", p.title)
                    put("emoji", p.emoji)
                    put("is_pomodoro", p.isPomodoro)
                    put("duration_minutes", p.durationMinutes)
                    if (p.startTime != null) put("start_time", p.startTime.toString())
                    if (p.endTime != null) put("end_time", p.endTime.toString())
                    put("days_of_week", JSONArray(p.daysOfWeek.map { it.name }))
                    put("block_mode", p.blockMode.name)
                    put("blocked_packages", JSONArray(p.blockedPackages))
                    put("ambient_sound", p.ambientSound)
                    put("is_enabled", p.isEnabled)
                })
            }
            root.put("focus_plans", plansArr)

            root.put("settings", JSONObject().apply {
                put("amoled_dark", prefs.amoledDarkMode)
                put("dynamic_colors", prefs.dynamicColors)
                put("unlock_grace_minutes", prefs.unlockGraceMinutes)
                put("ask_journal_on_unlock", prefs.askJournalOnUnlock)
                put("focus_block_distractions", prefs.focusBlockDistractions)
                put("instagram_dms_only", prefs.instagramDmsOnly)
                put("youtube_study_mode", prefs.youtubeStudyMode)
                put("youtube_auto_skip_ads", prefs.youtubeAutoSkipAds)
                put("analysis_cadence_daily", prefs.analysisCadenceDaily)
                put("youtube_whitelist", prefs.youtubeWhitelistKeywords)
                put("adult_site_shield", prefs.adultSiteShieldEnabled)
                put("bedtime_enabled", prefs.bedtimeEnabled)
                put("bedtime_start_hour", prefs.bedtimeStartHour)
                put("bedtime_start_minute", prefs.bedtimeStartMinute)
                put("bedtime_end_hour", prefs.bedtimeEndHour)
                put("bedtime_end_minute", prefs.bedtimeEndMinute)
                put("wallpaper_template", prefs.wallpaperTemplate.name)
            })

            return root.toString(2)
        }

        private fun parseRule(obj: JSONObject): BlockRule {
            val featuresArr = obj.optJSONArray("feature_targets") ?: JSONArray()
            val features = buildList {
                for (j in 0 until featuresArr.length()) {
                    runCatching { FeatureTarget.valueOf(featuresArr.getString(j)) }.getOrNull()?.let(::add)
                }
            }
            val daysArr = obj.optJSONArray("days_of_week")
            val days = if (daysArr == null) {
                DayOfWeek.entries.toSet()
            } else {
                buildSet {
                    for (j in 0 until daysArr.length()) {
                        runCatching { DayOfWeek.valueOf(daysArr.getString(j)) }.getOrNull()?.let(::add)
                    }
                }
            }

            return BlockRule(
                packageName = obj.getString("package_name"),
                appName = obj.optString("app_name", obj.getString("package_name")),
                blockType = runCatching { BlockType.valueOf(obj.getString("block_type")) }
                    .getOrDefault(BlockType.FULL_APP),
                featureTargets = features,
                unlockChallenge = runCatching { UnlockChallenge.valueOf(obj.getString("unlock_challenge")) }
                    .getOrDefault(UnlockChallenge.HOLD),
                holdDurationSec = obj.optInt("hold_duration_sec", 5),
                targetSteps = obj.optInt("target_steps", 15).coerceIn(5, 200),
                mathOperation = runCatching { MathOperation.valueOf(obj.optString("math_operation", "ADDITION")) }
                    .getOrDefault(MathOperation.ADDITION),
                mathDifficulty = runCatching { ChallengeDifficulty.valueOf(obj.optString("math_difficulty", "MEDIUM")) }
                    .getOrDefault(ChallengeDifficulty.MEDIUM),
                customSentence = obj.optString("custom_sentence", ""),
                dailyBudgetMinutes = if (obj.has("daily_budget_minutes")) obj.getInt("daily_budget_minutes") else null,
                scheduleStart = if (obj.has("schedule_start")) runCatching { LocalTime.parse(obj.getString("schedule_start")) }.getOrNull() else null,
                scheduleEnd = if (obj.has("schedule_end")) runCatching { LocalTime.parse(obj.getString("schedule_end")) }.getOrNull() else null,
                daysOfWeek = days,
                isStrictMode = obj.optBoolean("is_strict_mode", false),
                isEnabled = obj.optBoolean("is_enabled", true)
            )
        }
    }
}
