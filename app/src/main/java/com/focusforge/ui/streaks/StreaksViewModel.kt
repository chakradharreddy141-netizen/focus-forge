package com.focusforge.ui.streaks

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.StreakDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.WallpaperTemplate
import com.focusforge.domain.model.Streak
import com.focusforge.domain.streak.StreakManager
import com.focusforge.wallpaper.StreakWallpaperGenerator
import com.focusforge.wallpaper.WallpaperTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class StreaksUiState(
    val streaks: List<Streak> = emptyList(),
    val consistencyByStreak: Map<Long, StreakManager.ConsistencySummary> = emptyMap(),
    val showAddDialog: Boolean = false,
    val showWallpaperStudio: Boolean = false,
    val selectedStreak: Streak? = null,
    val heatmapData: Map<LocalDate, Boolean> = emptyMap(),
    val selectedTemplate: WallpaperTemplate = WallpaperTemplate.TEAL_FORGE,
    val previewBitmap: Bitmap? = null,
    val wallpaperMessage: String? = null
)

@HiltViewModel
class StreaksViewModel @Inject constructor(
    private val streakDao: StreakDao,
    private val streakManager: StreakManager,
    private val wallpaperGenerator: StreakWallpaperGenerator,
    private val preferences: FocusForgePreferences
) : ViewModel() {

    private val _showAddDialog = MutableStateFlow(false)
    private val _showWallpaperStudio = MutableStateFlow(false)
    private val _selectedStreak = MutableStateFlow<Streak?>(null)
    private val _heatmapData = MutableStateFlow<Map<LocalDate, Boolean>>(emptyMap())
    private val _consistencyMap = MutableStateFlow<Map<Long, StreakManager.ConsistencySummary>>(emptyMap())
    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    private val _wallpaperMessage = MutableStateFlow<String?>(null)

    private val dialogState = combine(
        _showAddDialog,
        _showWallpaperStudio,
        _selectedStreak,
        _heatmapData,
        _previewBitmap
    ) { add, studio, selected, heatmap, bmp ->
        listOf(add, studio, selected, heatmap, bmp)
    }

    val uiState: StateFlow<StreaksUiState> = combine(
        streakDao.getAllStreaks(),
        preferences.settings,
        dialogState,
        _consistencyMap,
        _wallpaperMessage
    ) { streaks, settings, d, consistencyMap, msg ->
        @Suppress("UNCHECKED_CAST")
        val selectedFromState = (d[2] as Streak?)?.let { sel -> streaks.firstOrNull { it.id == sel.id } }
            ?: streaks.firstOrNull()

        StreaksUiState(
            streaks = streaks,
            consistencyByStreak = consistencyMap,
            showAddDialog = d[0] as Boolean,
            showWallpaperStudio = d[1] as Boolean,
            selectedStreak = selectedFromState,
            heatmapData = @Suppress("UNCHECKED_CAST") (d[3] as Map<LocalDate, Boolean>),
            selectedTemplate = settings.wallpaperTemplate,
            previewBitmap = d[4] as Bitmap?,
            wallpaperMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StreaksUiState()
    )

    init {
        viewModelScope.launch {
            streakDao.getAllStreaks().collect { list ->
                val map = list.associate { s -> s.id to streakManager.getConsistencySummary(s.id) }
                _consistencyMap.value = map
                val target = _selectedStreak.value?.let { cur -> list.firstOrNull { it.id == cur.id } }
                    ?: list.firstOrNull()
                if (target != null) {
                    _heatmapData.value = streakManager.getHeatmapData(target)
                }
            }
        }
    }

    fun showAddDialog() { _showAddDialog.value = true }
    fun hideAddDialog() { _showAddDialog.value = false }

    fun openWallpaperStudio() {
        _showWallpaperStudio.value = true
        _wallpaperMessage.value = null
        refreshPreview()
    }

    fun closeWallpaperStudio() {
        _showWallpaperStudio.value = false
    }

    fun selectStreak(streak: Streak?) {
        _selectedStreak.value = streak
        if (streak != null) {
            viewModelScope.launch {
                _heatmapData.value = streakManager.getHeatmapData(streak)
            }
        }
    }

    fun createStreak(name: String, emoji: String, showOnWallpaper: Boolean) {
        viewModelScope.launch {
            streakManager.createStreak(name, emoji, showOnWallpaper)
            _showAddDialog.value = false
        }
    }

    fun checkIn(streakId: Long) {
        viewModelScope.launch {
            streakManager.checkIn(streakId)
            val summary = streakManager.getConsistencySummary(streakId)
            _consistencyMap.value = _consistencyMap.value + (streakId to summary)
            _selectedStreak.value?.let {
                _heatmapData.value = streakManager.getHeatmapData(it)
            }
        }
    }

    fun resetStreak(streakId: Long) {
        viewModelScope.launch {
            streakManager.resetStreak(streakId)
            val summary = streakManager.getConsistencySummary(streakId)
            _consistencyMap.value = _consistencyMap.value + (streakId to summary)
            _selectedStreak.value?.let {
                _heatmapData.value = streakManager.getHeatmapData(it)
            }
        }
    }

    fun deleteStreak(streak: Streak) {
        viewModelScope.launch {
            streakManager.deleteStreak(streak)
            if (_selectedStreak.value?.id == streak.id) {
                _selectedStreak.value = null
            }
        }
    }

    fun toggleWallpaper(streak: Streak) {
        viewModelScope.launch {
            streakDao.updateStreak(streak.copy(showOnWallpaper = !streak.showOnWallpaper))
        }
    }

    fun selectWallpaperTemplate(template: WallpaperTemplate) {
        viewModelScope.launch {
            preferences.setWallpaperTemplate(template)
            refreshPreview(template)
        }
    }

    private fun refreshPreview(template: WallpaperTemplate? = null) {
        viewModelScope.launch {
            val tmpl = template ?: preferences.getSnapshot().wallpaperTemplate
            _previewBitmap.value = wallpaperGenerator.generateBitmap(tmpl, width = 540, height = 1170)
        }
    }

    fun applyWallpaper(target: WallpaperTarget) {
        viewModelScope.launch {
            val tmpl = preferences.getSnapshot().wallpaperTemplate
            val ok = wallpaperGenerator.applyWallpaper(tmpl, target)
            _wallpaperMessage.value = if (ok) {
                "Wallpaper applied to ${target.name.lowercase().replace('_', ' ')}!"
            } else {
                "Could not set wallpaper. Check permissions."
            }
        }
    }
}
