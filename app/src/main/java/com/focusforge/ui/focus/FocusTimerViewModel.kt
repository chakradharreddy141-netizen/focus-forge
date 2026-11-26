package com.focusforge.ui.focus

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.domain.timer.AmbientSoundEngine
import com.focusforge.service.FocusTimerService
import com.focusforge.service.FocusTimerService.TimerState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class FocusUiState(
    val timerState: TimerState = TimerState.IDLE,
    val remainingMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val totalMs: Long = 0L,
    val selectedMinutes: Int = 25,
    val focusType: FocusType = FocusType.POMODORO,
    val blockDistractionsDuringFocus: Boolean = true,
    val activeSound: AmbientSound = AmbientSound.NONE,
    val soundVolume: Float = 0.45f,
    val sessionHistory: List<FocusSession> = emptyList()
)

@HiltViewModel
class FocusTimerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val focusSessionDao: FocusSessionDao,
    private val preferences: FocusForgePreferences,
    private val ambientSoundEngine: AmbientSoundEngine
) : ViewModel() {

    private val _selectedMinutes = MutableStateFlow(25)
    private val _focusType = MutableStateFlow(FocusType.POMODORO)

    private val timerFlows = combine(
        FocusTimerService.timerState,
        FocusTimerService.remainingMs,
        FocusTimerService.elapsedMs,
        FocusTimerService.totalMs
    ) { state, rem, elapsed, total ->
        listOf(state, rem, elapsed, total)
    }

    private val configFlows = combine(
        _selectedMinutes,
        _focusType,
        preferences.settings,
        ambientSoundEngine.activeSound,
        ambientSoundEngine.volume
    ) { mins, type, settings, sound, vol ->
        listOf(mins, type, settings.focusBlockDistractions, sound, vol)
    }

    val uiState: StateFlow<FocusUiState> = combine(
        timerFlows,
        configFlows,
        focusSessionDao.getAllSessions()
    ) { t, c, history ->
        FocusUiState(
            timerState = t[0] as TimerState,
            remainingMs = t[1] as Long,
            elapsedMs = t[2] as Long,
            totalMs = t[3] as Long,
            selectedMinutes = c[0] as Int,
            focusType = c[1] as FocusType,
            blockDistractionsDuringFocus = c[2] as Boolean,
            activeSound = c[3] as AmbientSound,
            soundVolume = c[4] as Float,
            sessionHistory = history
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FocusUiState()
    )

    fun setMinutes(minutes: Int) {
        _selectedMinutes.value = minutes
    }

    fun setFocusType(type: FocusType) {
        _focusType.value = type
        _selectedMinutes.value = when (type) {
            FocusType.POMODORO -> 25
            FocusType.TIMER -> 45
            FocusType.STOPWATCH -> 0
        }
    }

    fun setBlockDistractions(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFocusBlockDistractions(enabled)
        }
    }

    fun selectAmbientSound(sound: AmbientSound) {
        ambientSoundEngine.selectSound(sound)
    }

    fun setSoundVolume(vol: Float) {
        ambientSoundEngine.setVolume(vol)
    }

    fun startTimer() {
        val durationMs = _selectedMinutes.value * 60 * 1000L
        val intent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_START
            putExtra(FocusTimerService.EXTRA_DURATION_MS, durationMs)
            putExtra(FocusTimerService.EXTRA_FOCUS_TYPE, _focusType.value.name)
        }
        context.startForegroundService(intent)

        viewModelScope.launch {
            focusSessionDao.insertSession(
                FocusSession(
                    type = _focusType.value,
                    durationMinutes = _selectedMinutes.value,
                    startedAt = Instant.now()
                )
            )
        }
    }

    fun pauseTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).apply {
                action = FocusTimerService.ACTION_PAUSE
            }
        )
    }

    fun resumeTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).apply {
                action = FocusTimerService.ACTION_RESUME
            }
        )
    }

    fun stopTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).apply {
                action = FocusTimerService.ACTION_STOP
            }
        )
    }
}
