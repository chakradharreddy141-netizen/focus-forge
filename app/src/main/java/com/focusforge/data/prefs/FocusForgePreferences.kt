package com.focusforge.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "focusforge_prefs")

enum class WallpaperTemplate {
    MINIMAL_AMOLED,
    DARK_SLATE,
    TEAL_FORGE,
    BOLD_TYPOGRAPHIC
}

data class FocusForgeSettings(
    val onboardingCompleted: Boolean = false,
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
    val customDetectorsJson: String = ""
)

@Singleton
class FocusForgePreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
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
    }

    val settings: Flow<FocusForgeSettings> = context.dataStore.data.map { prefs ->
        FocusForgeSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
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
            customDetectorsJson = prefs[Keys.CUSTOM_DETECTORS_JSON] ?: ""
        )
    }

    suspend fun getSnapshot(): FocusForgeSettings = settings.first()

    suspend fun update(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    suspend fun setOnboardingCompleted(done: Boolean) = update { it[Keys.ONBOARDING_COMPLETED] = done }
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
}
