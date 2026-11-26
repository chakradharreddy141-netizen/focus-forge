package com.focusforge.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.StreakDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.service.FocusTimerService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class HomeUiState(
    val isServiceRunning: Boolean = false,
    val isFocusActive: Boolean = false,
    val activeRuleCount: Int = 0,
    val todayScreenTimeMinutes: Int = 0,
    val todayBlockedCount: Int = 0,
    val activeStreaks: List<Streak> = emptyList(),
    val topBlockedApps: List<UsageLog> = emptyList(),
    val bedtimeEnabled: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val blockRuleDao: BlockRuleDao,
    private val streakDao: StreakDao,
    private val usageLogDao: UsageLogDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        BlockAccessibilityService.isRunningFlow,
        FocusTimerService.timerState,
        blockRuleDao.getEnabledRules(),
        streakDao.getActiveStreaks(),
        usageLogDao.getLogsForDate(LocalDate.now()),
        preferences.settings
    ) { values ->
        val a11yRunning = values[0] as Boolean
        val timerState = values[1] as FocusTimerService.TimerState
        @Suppress("UNCHECKED_CAST")
        val rules = values[2] as List<com.focusforge.domain.model.BlockRule>
        @Suppress("UNCHECKED_CAST")
        val streaks = values[3] as List<Streak>
        @Suppress("UNCHECKED_CAST")
        val logs = values[4] as List<UsageLog>
        val settings = values[5] as com.focusforge.data.prefs.FocusForgeSettings

        HomeUiState(
            isServiceRunning = a11yRunning,
            isFocusActive = timerState == FocusTimerService.TimerState.RUNNING,
            activeRuleCount = rules.size,
            todayScreenTimeMinutes = logs.sumOf { it.totalMinutes },
            todayBlockedCount = logs.sumOf { it.blockedCount },
            activeStreaks = streaks,
            topBlockedApps = logs.filter { it.blockedCount > 0 }.sortedByDescending { it.blockedCount }.take(5),
            bedtimeEnabled = settings.bedtimeEnabled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            usageStatsRepository.syncToday()
        }
    }
}
