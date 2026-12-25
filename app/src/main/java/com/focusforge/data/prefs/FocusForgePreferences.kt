package com.focusforge.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.focusforge.domain.model.ChallengeDifficulty
import com.focusforge.domain.model.MathOperation
import com.focusforge.domain.model.UnlockChallenge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "focusforge_prefs")

enum class AppThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class WallpaperTemplate {
    MINIMAL_AMOLED,
    DARK_SLATE,
    TEAL_FORGE,
    BOLD_TYPOGRAPHIC
}

enum class FlipClockTheme(val label: String) {
    MIDNIGHT("Blue hour"),
    PAPER_LIGHT("Paper White"),
    WARM_CREAM("Warm Oat"),
    CORAL_BEACH("Coral Coast"),
    CRIMSON_MOON("Crimson Moon"),
    INDIGO_NIGHT("Indigo Moon"),
    TEAL_ALPINE("Teal Pines"),
    WINTER_SLEIGH("Winter Moon"),
    RETRO_AMBER("Retro Amber"),
    AURORA("Aurora"),
    ORCHID("Orchid")
}

enum class FlipClockFont(val label: String) {
    CLASSIC("Classic Condensed"),
    MODERN("Modern Rounded"),
    MONO("Digital Mono")
}

enum class FlipClockDisplayStyle(val label: String) {
    DIGITAL("Flip Cards"),
    ANALOG("Analog Dial")
}

data class FocusForgeSettings(
    val onboardingCompleted: Boolean = false,
    val appThemeMode: AppThemeMode = AppThemeMode.DARK,
    val amoledDarkMode: Boolean = true,
    val dynamicColors: Boolean = false,
    val unlockGraceMinutes: Int = 5,
    val askJournalOnUnlock: Boolean = true,
    val antiTamperGuard: Boolean = false,
    val focusBlockDistractions: Boolean = true,
    val bedtimeEnabled: Boolean = false,
    val bedtimeStartHour: Int = 23,
    val bedtimeStartMinute: Int = 0,
    val bedtimeEndHour: Int = 6,
    val bedtimeEndMinute: Int = 30,
    val grayscaleOverlayCue: Boolean = true,
    val instagramDmsOnly: Boolean = false,
    val youtubeStudyMode: Boolean = false,
    val youtubeWhitelistKeywords: String = "lecture,tutorial,course,mit,stanford,nptel,khan academy,documentary,coding",
    val instantFeatureBlock: Boolean = true,
    val autoUpdateWallpaper: Boolean = true,
    val wallpaperTemplate: WallpaperTemplate = WallpaperTemplate.TEAL_FORGE,
    val adultSiteShieldEnabled: Boolean = false,
    val strictLockUntilEpochMs: Long = 0L,
    val customDetectorsJson: String = "",
    val youtubeAutoSkipAds: Boolean = false,
    val analysisCadenceDaily: Boolean = true,
    val featureChallengeType: UnlockChallenge = UnlockChallenge.HOLD,
    val featureHoldSec: Int = 7,
    val featureTargetSteps: Int = 15,
    val featureMathOp: MathOperation = MathOperation.ADDITION,
    val featureMathDiff: ChallengeDifficulty = ChallengeDifficulty.MEDIUM,
    val featureCustomSentence: String = "",
    val lastStepCounterRaw: Float = -1f,
    val lastStepCounterDate: String = "",
    val activeTimerSessionId: Long = 0L,
    val activeTimerElapsed: Long = 0L,
    val activeTimerCheckpoint: Long = 0L,
    val activeTimerEndEpochMs: Long = 0L,
    val activeTimerTotalMs: Long = 0L,
    val activeTimerPausedRemainingMs: Long = 0L,
    val activeTimerType: String = "POMODORO",
    val activeTimerTitle: String = "",
    val activeTimerMode: String = "STRICT",
    val activeTimerPackagesCsv: String = "",
    val flipTheme: FlipClockTheme = FlipClockTheme.MIDNIGHT,
    val flipUse24Hour: Boolean = false,
    val flipShowSeconds: Boolean = true,
    val flipShowDate: Boolean = true,
    val flipKeepScreenOn: Boolean = true,
    val flipTickSoundEnabled: Boolean = false,
    val flipDisplayStyle: FlipClockDisplayStyle = FlipClockDisplayStyle.DIGITAL,
    val flipFont: FlipClockFont = FlipClockFont.CLASSIC,
    val flipLandscapeScale: Float = 0.88f,
    val flipBrightness: Float = -1f,
    val flipBurnInProtection: Boolean = true,
    val todayIntention: String = "",
    val todayIntentionDate: String = "",
    val flipWorldZonesCsv: String = "America/New_York,Europe/London,Asia/Tokyo"
) {
    val activeTimerPackages: Set<String>
        get() = activeTimerPackagesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    val flipWorldZones: List<String>
        get() = flipWorldZonesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

@Singleton
class FocusForgePreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val AMOLED_DARK = booleanPreferencesKey("amoled_dark")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val UNLOCK_GRACE_MINUTES = intPreferencesKey("unlock_grace_minutes")
        val ASK_JOURNAL_ON_UNLOCK = booleanPreferencesKey("ask_journal_on_unlock")
        val ANTI_TAMPER_GUARD = booleanPreferencesKey("anti_tamper_guard")
        val FOCUS_BLOCK_DISTRACTIONS = booleanPreferencesKey("focus_block_distractions")
        val BEDTIME_ENABLED = booleanPreferencesKey("bedtime_enabled")
        val BEDTIME_START_HOUR = intPreferencesKey("bedtime_start_hour")
        val BEDTIME_START_MINUTE = intPreferencesKey("bedtime_start_minute")
        val BEDTIME_END_HOUR = intPreferencesKey("bedtime_end_hour")
        val BEDTIME_END_MINUTE = intPreferencesKey("bedtime_end_minute")
        val GRAYSCALE_OVERLAY_CUE = booleanPreferencesKey("grayscale_overlay_cue")
        val INSTAGRAM_DMS_ONLY = booleanPreferencesKey("instagram_dms_only")
        val YOUTUBE_STUDY_MODE = booleanPreferencesKey("youtube_study_mode")
        val YOUTUBE_WHITELIST = stringPreferencesKey("youtube_whitelist")
        val INSTANT_FEATURE_BLOCK = booleanPreferencesKey("instant_feature_block")
        val AUTO_UPDATE_WALLPAPER = booleanPreferencesKey("auto_update_wallpaper")
        val WALLPAPER_TEMPLATE = stringPreferencesKey("wallpaper_template")
        val ADULT_SITE_SHIELD = booleanPreferencesKey("adult_site_shield")
        val STRICT_LOCK_UNTIL = longPreferencesKey("strict_lock_until")
        val CUSTOM_DETECTORS_JSON = stringPreferencesKey("custom_detectors_json")
        val YOUTUBE_AUTO_SKIP_ADS = booleanPreferencesKey("youtube_auto_skip_ads")
        val ANALYSIS_CADENCE_DAILY = booleanPreferencesKey("analysis_cadence_daily")
        val FEATURE_CHALLENGE_TYPE = stringPreferencesKey("feature_challenge_type")
        val FEATURE_HOLD_SEC = intPreferencesKey("feature_hold_sec")
        val FEATURE_TARGET_STEPS = intPreferencesKey("feature_target_steps")
        val FEATURE_MATH_OP = stringPreferencesKey("feature_math_op")
        val FEATURE_MATH_DIFF = stringPreferencesKey("feature_math_diff")
        val FEATURE_CUSTOM_SENTENCE = stringPreferencesKey("feature_custom_sentence")
        val LAST_STEP_COUNTER_RAW = floatPreferencesKey("last_step_counter_raw")
        val LAST_STEP_COUNTER_DATE = stringPreferencesKey("last_step_counter_date")
        val ACTIVE_TIMER_SESSION_ID = longPreferencesKey("active_timer_session_id")
        val ACTIVE_TIMER_ELAPSED = longPreferencesKey("active_timer_elapsed")
        val ACTIVE_TIMER_CHECKPOINT = longPreferencesKey("active_timer_checkpoint")
        val ACTIVE_TIMER_END_EPOCH = longPreferencesKey("active_timer_end_epoch")
        val ACTIVE_TIMER_TOTAL_MS = longPreferencesKey("active_timer_total_ms")
        val ACTIVE_TIMER_PAUSED_MS = longPreferencesKey("active_timer_paused_ms")
        val ACTIVE_TIMER_TYPE = stringPreferencesKey("active_timer_type")
        val ACTIVE_TIMER_TITLE = stringPreferencesKey("active_timer_title")
        val ACTIVE_TIMER_MODE = stringPreferencesKey("active_timer_mode")
        val ACTIVE_TIMER_PACKAGES = stringPreferencesKey("active_timer_packages")
        val FLIP_THEME = stringPreferencesKey("flip_theme")
        val FLIP_USE_24H = booleanPreferencesKey("flip_use_24h")
        val FLIP_SHOW_SECONDS = booleanPreferencesKey("flip_show_seconds")
        val FLIP_SHOW_DATE = booleanPreferencesKey("flip_show_date")
        val FLIP_KEEP_SCREEN_ON = booleanPreferencesKey("flip_keep_screen_on")
        val FLIP_TICK_SOUND = booleanPreferencesKey("flip_tick_sound")
        val FLIP_DISPLAY_STYLE = stringPreferencesKey("flip_display_style")
        val FLIP_FONT = stringPreferencesKey("flip_font")
        val FLIP_LANDSCAPE_SCALE = floatPreferencesKey("flip_landscape_scale")
        val FLIP_BRIGHTNESS = floatPreferencesKey("flip_brightness")
        val FLIP_BURN_IN_PROTECTION = booleanPreferencesKey("flip_burn_in_protection")
        val TODAY_INTENTION = stringPreferencesKey("today_intention")
        val TODAY_INTENTION_DATE = stringPreferencesKey("today_intention_date")
        val FLIP_WORLD_ZONES = stringPreferencesKey("flip_world_zones")
    }

    val settings: Flow<FocusForgeSettings> = context.dataStore.data.map { prefs ->
        FocusForgeSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            appThemeMode = prefs[Keys.APP_THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            amoledDarkMode = prefs[Keys.AMOLED_DARK] ?: true,
            dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: false,
            unlockGraceMinutes = prefs[Keys.UNLOCK_GRACE_MINUTES] ?: 5,
            askJournalOnUnlock = prefs[Keys.ASK_JOURNAL_ON_UNLOCK] ?: true,
            antiTamperGuard = prefs[Keys.ANTI_TAMPER_GUARD] ?: false,
            focusBlockDistractions = prefs[Keys.FOCUS_BLOCK_DISTRACTIONS] ?: true,
            bedtimeEnabled = prefs[Keys.BEDTIME_ENABLED] ?: false,
            bedtimeStartHour = prefs[Keys.BEDTIME_START_HOUR] ?: 23,
            bedtimeStartMinute = prefs[Keys.BEDTIME_START_MINUTE] ?: 0,
            bedtimeEndHour = prefs[Keys.BEDTIME_END_HOUR] ?: 6,
            bedtimeEndMinute = prefs[Keys.BEDTIME_END_MINUTE] ?: 30,
            grayscaleOverlayCue = prefs[Keys.GRAYSCALE_OVERLAY_CUE] ?: true,
            instagramDmsOnly = prefs[Keys.INSTAGRAM_DMS_ONLY] ?: false,
            youtubeStudyMode = prefs[Keys.YOUTUBE_STUDY_MODE] ?: false,
            youtubeWhitelistKeywords = prefs[Keys.YOUTUBE_WHITELIST]
                ?: "lecture,tutorial,course,mit,stanford,nptel,khan academy,documentary,coding",
            instantFeatureBlock = prefs[Keys.INSTANT_FEATURE_BLOCK] ?: true,
            autoUpdateWallpaper = prefs[Keys.AUTO_UPDATE_WALLPAPER] ?: true,
            wallpaperTemplate = prefs[Keys.WALLPAPER_TEMPLATE]
                ?.let { runCatching { WallpaperTemplate.valueOf(it) }.getOrNull() }
                ?: WallpaperTemplate.TEAL_FORGE,
            adultSiteShieldEnabled = prefs[Keys.ADULT_SITE_SHIELD] ?: false,
            strictLockUntilEpochMs = prefs[Keys.STRICT_LOCK_UNTIL] ?: 0L,
            customDetectorsJson = prefs[Keys.CUSTOM_DETECTORS_JSON] ?: "",
            youtubeAutoSkipAds = prefs[Keys.YOUTUBE_AUTO_SKIP_ADS] ?: false,
            analysisCadenceDaily = prefs[Keys.ANALYSIS_CADENCE_DAILY] ?: true,
            featureChallengeType = prefs[Keys.FEATURE_CHALLENGE_TYPE]
                ?.let { runCatching { UnlockChallenge.valueOf(it) }.getOrNull() }
                ?: UnlockChallenge.HOLD,
            featureHoldSec = prefs[Keys.FEATURE_HOLD_SEC] ?: 7,
            featureTargetSteps = prefs[Keys.FEATURE_TARGET_STEPS] ?: 15,
            featureMathOp = prefs[Keys.FEATURE_MATH_OP]
                ?.let { runCatching { MathOperation.valueOf(it) }.getOrNull() }
                ?: MathOperation.ADDITION,
            featureMathDiff = prefs[Keys.FEATURE_MATH_DIFF]
                ?.let { runCatching { ChallengeDifficulty.valueOf(it) }.getOrNull() }
                ?: ChallengeDifficulty.MEDIUM,
            featureCustomSentence = prefs[Keys.FEATURE_CUSTOM_SENTENCE] ?: "",
            lastStepCounterRaw = prefs[Keys.LAST_STEP_COUNTER_RAW] ?: -1f,
            lastStepCounterDate = prefs[Keys.LAST_STEP_COUNTER_DATE] ?: "",
            activeTimerSessionId = prefs[Keys.ACTIVE_TIMER_SESSION_ID] ?: 0L,
            activeTimerElapsed = prefs[Keys.ACTIVE_TIMER_ELAPSED] ?: 0L,
            activeTimerCheckpoint = prefs[Keys.ACTIVE_TIMER_CHECKPOINT] ?: 0L,
            activeTimerEndEpochMs = prefs[Keys.ACTIVE_TIMER_END_EPOCH] ?: 0L,
            activeTimerTotalMs = prefs[Keys.ACTIVE_TIMER_TOTAL_MS] ?: 0L,
            activeTimerPausedRemainingMs = prefs[Keys.ACTIVE_TIMER_PAUSED_MS] ?: 0L,
            activeTimerType = prefs[Keys.ACTIVE_TIMER_TYPE] ?: "POMODORO",
            activeTimerTitle = prefs[Keys.ACTIVE_TIMER_TITLE] ?: "",
            activeTimerMode = prefs[Keys.ACTIVE_TIMER_MODE] ?: "STRICT",
            activeTimerPackagesCsv = prefs[Keys.ACTIVE_TIMER_PACKAGES] ?: "",
            flipTheme = prefs[Keys.FLIP_THEME]
                ?.let { runCatching { FlipClockTheme.valueOf(it) }.getOrNull() }
                ?: FlipClockTheme.MIDNIGHT,
            flipUse24Hour = prefs[Keys.FLIP_USE_24H] ?: false,
            flipShowSeconds = prefs[Keys.FLIP_SHOW_SECONDS] ?: true,
            flipShowDate = prefs[Keys.FLIP_SHOW_DATE] ?: true,
            flipKeepScreenOn = prefs[Keys.FLIP_KEEP_SCREEN_ON] ?: true,
            flipTickSoundEnabled = prefs[Keys.FLIP_TICK_SOUND] ?: false,
            flipDisplayStyle = prefs[Keys.FLIP_DISPLAY_STYLE]
                ?.let { runCatching { FlipClockDisplayStyle.valueOf(it) }.getOrNull() }
                ?: FlipClockDisplayStyle.DIGITAL,
            flipFont = prefs[Keys.FLIP_FONT]
                ?.let { runCatching { FlipClockFont.valueOf(it) }.getOrNull() }
                ?: FlipClockFont.CLASSIC,
            flipLandscapeScale = (prefs[Keys.FLIP_LANDSCAPE_SCALE] ?: 0.88f).coerceIn(0.55f, 1.0f),
            flipBrightness = prefs[Keys.FLIP_BRIGHTNESS] ?: -1f,
            flipBurnInProtection = prefs[Keys.FLIP_BURN_IN_PROTECTION] ?: true,
            todayIntention = prefs[Keys.TODAY_INTENTION] ?: "",
            todayIntentionDate = prefs[Keys.TODAY_INTENTION_DATE] ?: "",
            flipWorldZonesCsv = prefs[Keys.FLIP_WORLD_ZONES] ?: "America/New_York,Europe/London,Asia/Tokyo"
        )
    }

    // Device permissions, active timers and step counters stay on their original device.
    private val portable by lazy {
        mapOf(
            Keys.APP_THEME_MODE.name to "string",
            Keys.AMOLED_DARK.name to "boolean",
            Keys.DYNAMIC_COLORS.name to "boolean",
            Keys.UNLOCK_GRACE_MINUTES.name to "int",
            Keys.ASK_JOURNAL_ON_UNLOCK.name to "boolean",
            Keys.FOCUS_BLOCK_DISTRACTIONS.name to "boolean",
            Keys.BEDTIME_ENABLED.name to "boolean",
            Keys.BEDTIME_START_HOUR.name to "int",
            Keys.BEDTIME_START_MINUTE.name to "int",
            Keys.BEDTIME_END_HOUR.name to "int",
            Keys.BEDTIME_END_MINUTE.name to "int",
            Keys.GRAYSCALE_OVERLAY_CUE.name to "boolean",
            Keys.INSTAGRAM_DMS_ONLY.name to "boolean",
            Keys.YOUTUBE_STUDY_MODE.name to "boolean",
            Keys.YOUTUBE_WHITELIST.name to "string",
            Keys.INSTANT_FEATURE_BLOCK.name to "boolean",
            Keys.AUTO_UPDATE_WALLPAPER.name to "boolean",
            Keys.WALLPAPER_TEMPLATE.name to "string",
            Keys.ADULT_SITE_SHIELD.name to "boolean",
            Keys.CUSTOM_DETECTORS_JSON.name to "string",
            Keys.YOUTUBE_AUTO_SKIP_ADS.name to "boolean",
            Keys.ANALYSIS_CADENCE_DAILY.name to "boolean",
            Keys.FEATURE_CHALLENGE_TYPE.name to "string",
            Keys.FEATURE_HOLD_SEC.name to "int",
            Keys.FEATURE_TARGET_STEPS.name to "int",
            Keys.FEATURE_MATH_OP.name to "string",
            Keys.FEATURE_MATH_DIFF.name to "string",
            Keys.FEATURE_CUSTOM_SENTENCE.name to "string",
            Keys.FLIP_THEME.name to "string",
            Keys.FLIP_USE_24H.name to "boolean",
            Keys.FLIP_SHOW_SECONDS.name to "boolean",
            Keys.FLIP_SHOW_DATE.name to "boolean",
            Keys.FLIP_KEEP_SCREEN_ON.name to "boolean",
            Keys.FLIP_TICK_SOUND.name to "boolean",
            Keys.FLIP_DISPLAY_STYLE.name to "string",
            Keys.FLIP_FONT.name to "string",
            Keys.FLIP_LANDSCAPE_SCALE.name to "float",
            Keys.FLIP_BRIGHTNESS.name to "float",
            Keys.FLIP_BURN_IN_PROTECTION.name to "boolean",
            Keys.TODAY_INTENTION.name to "string",
            Keys.TODAY_INTENTION_DATE.name to "string",
            Keys.FLIP_WORLD_ZONES.name to "string",
        )
    }

    internal suspend fun portableSettings() = context.dataStore.data.first().asMap()
        .filterKeys { it.name in portable }.mapKeys { it.key.name }

    internal suspend fun restoreSettings(values: Map<String, Any>) {
        context.dataStore.edit { prefs ->
            prefs.asMap().keys.filter { it.name in portable }.forEach { prefs.remove(it) }
            values.forEach { (name, value) ->
                when (portable[name]) {
                    "string" -> prefs[stringPreferencesKey(name)] = value as String
                    "boolean" -> prefs[booleanPreferencesKey(name)] = value as Boolean
                    "int" -> prefs[intPreferencesKey(name)] = (value as Number).toInt()
                    "float" -> prefs[floatPreferencesKey(name)] = (value as Number).toFloat()
                    "long" -> prefs[longPreferencesKey(name)] = (value as Number).toLong()
                    else -> error("Unknown setting")
                }
            }
        }
    }

    suspend fun getSnapshot(): FocusForgeSettings = settings.first()

    suspend fun update(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    suspend fun setOnboardingCompleted(done: Boolean) = update { it[Keys.ONBOARDING_COMPLETED] = done }
    suspend fun setAppThemeMode(mode: AppThemeMode) = update { it[Keys.APP_THEME_MODE] = mode.name }
    suspend fun setAmoledDarkMode(enabled: Boolean) = update { it[Keys.AMOLED_DARK] = enabled }
    suspend fun setDynamicColors(enabled: Boolean) = update { it[Keys.DYNAMIC_COLORS] = enabled }
    suspend fun setUnlockGraceMinutes(minutes: Int) = update { it[Keys.UNLOCK_GRACE_MINUTES] = minutes.coerceIn(1, 60) }
    suspend fun setAskJournalOnUnlock(enabled: Boolean) = update { it[Keys.ASK_JOURNAL_ON_UNLOCK] = enabled }
    suspend fun setAntiTamperGuard(enabled: Boolean) = update { it[Keys.ANTI_TAMPER_GUARD] = enabled }
    suspend fun setFocusBlockDistractions(enabled: Boolean) = update { it[Keys.FOCUS_BLOCK_DISTRACTIONS] = enabled }
    suspend fun setBedtimeEnabled(enabled: Boolean) = update { it[Keys.BEDTIME_ENABLED] = enabled }
    suspend fun setBedtimeSchedule(startH: Int, startM: Int, endH: Int, endM: Int) = update {
        it[Keys.BEDTIME_START_HOUR] = startH
        it[Keys.BEDTIME_START_MINUTE] = startM
        it[Keys.BEDTIME_END_HOUR] = endH
        it[Keys.BEDTIME_END_MINUTE] = endM
    }
    suspend fun setGrayscaleOverlayCue(enabled: Boolean) = update { it[Keys.GRAYSCALE_OVERLAY_CUE] = enabled }
    suspend fun setInstagramDmsOnly(enabled: Boolean) = update { it[Keys.INSTAGRAM_DMS_ONLY] = enabled }
    suspend fun setYoutubeStudyMode(enabled: Boolean) = update { it[Keys.YOUTUBE_STUDY_MODE] = enabled }
    suspend fun setYoutubeWhitelistKeywords(keywords: String) = update { it[Keys.YOUTUBE_WHITELIST] = keywords }
    suspend fun setInstantFeatureBlock(enabled: Boolean) = update { it[Keys.INSTANT_FEATURE_BLOCK] = enabled }
    suspend fun setAutoUpdateWallpaper(enabled: Boolean) = update { it[Keys.AUTO_UPDATE_WALLPAPER] = enabled }
    suspend fun setWallpaperTemplate(template: WallpaperTemplate) = update { it[Keys.WALLPAPER_TEMPLATE] = template.name }
    suspend fun setAdultSiteShield(enabled: Boolean) = update { it[Keys.ADULT_SITE_SHIELD] = enabled }
    suspend fun setStrictLockUntil(epochMs: Long) = update { it[Keys.STRICT_LOCK_UNTIL] = epochMs }
    suspend fun setCustomDetectorsJson(json: String) = update { it[Keys.CUSTOM_DETECTORS_JSON] = json }
    suspend fun setYoutubeAutoSkipAds(enabled: Boolean) = update { it[Keys.YOUTUBE_AUTO_SKIP_ADS] = enabled }
    suspend fun setAnalysisCadenceDaily(daily: Boolean) = update { it[Keys.ANALYSIS_CADENCE_DAILY] = daily }
    suspend fun setFeatureChallengeConfig(
        challenge: UnlockChallenge,
        holdSec: Int,
        targetSteps: Int,
        mathOp: MathOperation,
        mathDiff: ChallengeDifficulty,
        customSentence: String
    ) = update {
        it[Keys.FEATURE_CHALLENGE_TYPE] = challenge.name
        it[Keys.FEATURE_HOLD_SEC] = holdSec.coerceIn(3, 120)
        it[Keys.FEATURE_TARGET_STEPS] = targetSteps.coerceIn(5, 200)
        it[Keys.FEATURE_MATH_OP] = mathOp.name
        it[Keys.FEATURE_MATH_DIFF] = mathDiff.name
        it[Keys.FEATURE_CUSTOM_SENTENCE] = customSentence.trim()
    }
    suspend fun setStepCounterState(rawValue: Float, dateStr: String) = update {
        it[Keys.LAST_STEP_COUNTER_RAW] = rawValue
        it[Keys.LAST_STEP_COUNTER_DATE] = dateStr
    }

    suspend fun setActiveTimerState(
        timerSessionId: Long, timerElapsed: Long, timerCheckpoint: Long,
        endEpochMs: Long,
        totalMs: Long,
        pausedRemainingMs: Long,
        type: String,
        title: String?,
        mode: String,
        packages: Set<String>
    ) = update {
        it[Keys.ACTIVE_TIMER_SESSION_ID] = timerSessionId
        it[Keys.ACTIVE_TIMER_ELAPSED] = timerElapsed
        it[Keys.ACTIVE_TIMER_CHECKPOINT] = timerCheckpoint
        it[Keys.ACTIVE_TIMER_END_EPOCH] = endEpochMs
        it[Keys.ACTIVE_TIMER_TOTAL_MS] = totalMs
        it[Keys.ACTIVE_TIMER_PAUSED_MS] = pausedRemainingMs
        it[Keys.ACTIVE_TIMER_TYPE] = type
        it[Keys.ACTIVE_TIMER_TITLE] = title.orEmpty()
        it[Keys.ACTIVE_TIMER_MODE] = mode
        it[Keys.ACTIVE_TIMER_PACKAGES] = packages.joinToString(",")
    }

    suspend fun clearActiveTimerState() = update {
        it[Keys.ACTIVE_TIMER_SESSION_ID] = 0L
        it[Keys.ACTIVE_TIMER_ELAPSED] = 0L
        it[Keys.ACTIVE_TIMER_CHECKPOINT] = 0L
        it[Keys.ACTIVE_TIMER_END_EPOCH] = 0L
        it[Keys.ACTIVE_TIMER_TOTAL_MS] = 0L
        it[Keys.ACTIVE_TIMER_PAUSED_MS] = 0L
        it[Keys.ACTIVE_TIMER_TYPE] = "POMODORO"
        it[Keys.ACTIVE_TIMER_TITLE] = ""
        it[Keys.ACTIVE_TIMER_MODE] = "STRICT"
        it[Keys.ACTIVE_TIMER_PACKAGES] = ""
    }

    suspend fun setFlipTheme(theme: FlipClockTheme) = update { it[Keys.FLIP_THEME] = theme.name }
    suspend fun setFlipUse24Hour(use24h: Boolean) = update { it[Keys.FLIP_USE_24H] = use24h }
    suspend fun setFlipShowSeconds(show: Boolean) = update { it[Keys.FLIP_SHOW_SECONDS] = show }
    suspend fun setFlipShowDate(show: Boolean) = update { it[Keys.FLIP_SHOW_DATE] = show }
    suspend fun setFlipKeepScreenOn(keep: Boolean) = update { it[Keys.FLIP_KEEP_SCREEN_ON] = keep }
    suspend fun setFlipTickSoundEnabled(enabled: Boolean) = update { it[Keys.FLIP_TICK_SOUND] = enabled }
    suspend fun setFlipDisplayStyle(style: FlipClockDisplayStyle) = update { it[Keys.FLIP_DISPLAY_STYLE] = style.name }
    suspend fun setFlipFont(font: FlipClockFont) = update { it[Keys.FLIP_FONT] = font.name }
    suspend fun setFlipLandscapeScale(scale: Float) = update { it[Keys.FLIP_LANDSCAPE_SCALE] = scale.coerceIn(0.55f, 1.0f) }
    suspend fun setFlipBrightness(brightness: Float) = update {
        it[Keys.FLIP_BRIGHTNESS] = if (brightness < 0f) -1f else brightness.coerceIn(0.05f, 1.0f)
    }
    suspend fun setFlipBurnInProtection(enabled: Boolean) = update { it[Keys.FLIP_BURN_IN_PROTECTION] = enabled }
    suspend fun setTodayIntention(intention: String, dateStr: String) = update {
        it[Keys.TODAY_INTENTION] = intention.trim()
        it[Keys.TODAY_INTENTION_DATE] = dateStr
    }
    suspend fun setFlipWorldZones(zones: List<String>) = update { it[Keys.FLIP_WORLD_ZONES] = zones.joinToString(",") }
}
