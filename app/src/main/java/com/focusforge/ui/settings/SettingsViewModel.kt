package com.focusforge.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.backup.ConfigBackupManager
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.data.usage.HealthConnectStepSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: FocusForgeSettings = FocusForgeSettings(),
    val statusMessage: String? = null,
    val hasHealthConnectSteps: Boolean = false,
    val healthConnectStatus: HealthConnectStepSyncManager.Status = HealthConnectStepSyncManager.Status.UNAVAILABLE
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: FocusForgePreferences,
    private val archive: com.focusforge.data.backup.PersonalArchive,
    private val backupManager: ConfigBackupManager,
    val healthConnectStepSyncManager: HealthConnectStepSyncManager
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _hcGranted = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferences.settings,
        _statusMessage,
        _hcGranted
    ) { s, msg, hc ->
        SettingsUiState(
            settings = s,
            statusMessage = msg,
            hasHealthConnectSteps = hc,
            healthConnectStatus = healthConnectStepSyncManager.getStatus()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    init {
        refreshHealthConnect()
    }

    fun refreshHealthConnect() {
        viewModelScope.launch {
            val granted = healthConnectStepSyncManager.hasStepReadPermission()
            _hcGranted.value = granted
            if (granted) {
                healthConnectStepSyncManager.syncRecentDays(7)
            }
        }
    }

    val transferring = MutableStateFlow(false)

    fun transfer(uri: android.net.Uri, password: CharArray, restoring: Boolean) {
        if (!transferring.compareAndSet(false, true)) {
            password.fill(' ')
            return
        }
        viewModelScope.launch {
            try {
                _statusMessage.value = archive.transfer(uri, password, restoring)
            } finally {
                transferring.value = false
                password.fill(' ')
            }
        }
    }

    fun clearMessage() { _statusMessage.value = null }

    fun setAppThemeMode(mode: com.focusforge.data.prefs.AppThemeMode) {
        viewModelScope.launch { preferences.setAppThemeMode(mode) }
    }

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

    fun setStrictLockHours(hours: Int) {
        viewModelScope.launch {
            val targetMs = if (hours <= 0) 0L else System.currentTimeMillis() + hours * 3_600_000L
            preferences.setStrictLockUntil(targetMs)
            _statusMessage.value = if (hours <= 0) {
                "Timed Strict Lockout cleared."
            } else {
                "Timed Strict Lockout active for ${hours}h (requires Anti-Tamper Guard)."
            }
        }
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
                _statusMessage.value = "Imported ${summary.rulesCount} rules, ${summary.sitesCount} sites, ${summary.streaksCount} streaks, ${summary.plansCount} plans."
            }.onFailure {
                _statusMessage.value = "Import failed: ${it.localizedMessage}"
            }
        }
    }

    suspend fun getShareableJson(): String = backupManager.exportToJson()
}
