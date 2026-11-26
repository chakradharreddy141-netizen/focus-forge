package com.focusforge.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.backup.ConfigBackupManager
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: FocusForgeSettings = FocusForgeSettings(),
    val statusMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: FocusForgePreferences,
    private val backupManager: ConfigBackupManager
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferences.settings,
        _statusMessage
    ) { s, msg ->
        SettingsUiState(settings = s, statusMessage = msg)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun clearMessage() { _statusMessage.value = null }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch { preferences.setAmoledDarkMode(enabled) }
    }

    fun setDynamicColors(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColors(enabled) }
    }

    fun setUnlockGraceMinutes(mins: Int) {
        viewModelScope.launch { preferences.setUnlockGraceMinutes(mins) }
    }

    fun setAskJournal(enabled: Boolean) {
        viewModelScope.launch { preferences.setAskJournalOnUnlock(enabled) }
    }

    fun setGrayscaleCue(enabled: Boolean) {
        viewModelScope.launch { preferences.setGrayscaleOverlayCue(enabled) }
    }

    fun setAntiTamper(enabled: Boolean) {
        viewModelScope.launch { preferences.setAntiTamperGuard(enabled) }
    }

    fun setAutoUpdateWallpaper(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoUpdateWallpaper(enabled) }
    }

    fun setBedtimeEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBedtimeEnabled(enabled) }
    }

    fun setBedtimePreset(startH: Int, startM: Int, endH: Int, endM: Int) {
        viewModelScope.launch { preferences.setBedtimeSchedule(startH, startM, endH, endM) }
    }

    fun reopenOnboarding() {
        viewModelScope.launch { preferences.setOnboardingCompleted(false) }
    }

    fun exportToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = backupManager.exportToJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                _statusMessage.value = "Configuration exported successfully!"
            }.onFailure {
                _statusMessage.value = "Export failed: ${it.localizedMessage}"
            }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText()
                } ?: error("Empty file")
                backupManager.importFromJson(json)
            }.onSuccess { summary ->
                _statusMessage.value = "Imported ${summary.rulesCount} rules, ${summary.sitesCount} sites, ${summary.streaksCount} streaks."
            }.onFailure {
                _statusMessage.value = "Import failed: ${it.localizedMessage}"
            }
        }
    }

    suspend fun getShareableJson(): String = backupManager.exportToJson()
}
