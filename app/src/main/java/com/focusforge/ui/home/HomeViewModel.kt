package com.focusforge.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BehaviorEventDao
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.DailyProgressLogDao
import com.focusforge.data.db.DailyStepLogDao
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.data.db.JournalEntryDao
import com.focusforge.data.db.StreakDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.usage.HealthConnectStepSyncManager
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.analytics.PersonalityAnalyzer
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.DailyProgressLog
import com.focusforge.domain.model.DailyStepLog
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.JournalEntry
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.service.FocusTimerService
import com.focusforge.util.currentDateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class HomeUiState(
    val isServiceRunning: Boolean = false,
    val isFocusActive: Boolean = false,
    val activeRuleCount: Int = 0,
    val todayScreenTimeMinutes: Int = 0,
    val todayBlockedCount: Int = 0,
    val todaySteps: Int = 0,
    val rankTitle: String = "Bronze 1",
    val totalXp: Int = 0,
    val disciplineScore: Int = 75,
    val archetypeTitle: String = "Fresh Day",
    val activeStreaks: List<Streak> = emptyList(),
    val topBlockedApps: List<UsageLog> = emptyList(),
    val bedtimeEnabled: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val blockRuleDao: BlockRuleDao,
    private val streakDao: StreakDao,
    private val usageLogDao: UsageLogDao,
    private val journalEntryDao: JournalEntryDao,
    private val behaviorEventDao: BehaviorEventDao,
    private val dailyStepLogDao: DailyStepLogDao,
    private val focusSessionDao: FocusSessionDao,
    private val dailyProgressLogDao: DailyProgressLogDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository,
    private val healthConnectStepSyncManager: HealthConnectStepSyncManager
) : ViewModel() {

    private val todayDataFlow = currentDateFlow().flatMapLatest { today ->
        combine(
            usageLogDao.getLogsForDate(today),
            dailyStepLogDao.observeForDate(today)
        ) { logs, stepLog ->
            Triple(today, logs, stepLog)
        }
    }

    private val coreSignals = combine(
        BlockAccessibilityService.isRunningFlow,
        FocusTimerService.timerState,
        blockRuleDao.getEnabledRules(),
        streakDao.getActiveStreaks(),
        todayDataFlow,
        preferences.settings
    ) { values -> values }

    private val behaviorSignals = combine(
        journalEntryDao.getRecentEntries(40),
        behaviorEventDao.getRecentEvents(100),
        focusSessionDao.getAllSessions(),
        dailyProgressLogDao.getAllLogs()
    ) { journals, events, sessions, historyLogs ->
        listOf(journals, events, sessions, historyLogs)
    }

    val uiState: StateFlow<HomeUiState> = combine(coreSignals, behaviorSignals) { core, beh ->
        val a11yRunning = core[0] as Boolean
        val timerState = core[1] as FocusTimerService.TimerState
        @Suppress("UNCHECKED_CAST")
        val rules = core[2] as List<com.focusforge.domain.model.BlockRule>
        @Suppress("UNCHECKED_CAST")
        val streaks = core[3] as List<Streak>
        @Suppress("UNCHECKED_CAST")
        val todayTriple = core[4] as Triple<LocalDate, List<UsageLog>, DailyStepLog?>
        val today = todayTriple.first
        val logs = todayTriple.second
        val stepLog = todayTriple.third
        val settings = core[5] as com.focusforge.data.prefs.FocusForgeSettings

        @Suppress("UNCHECKED_CAST")
        val journals = beh[0] as List<JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val events = beh[1] as List<BehaviorEvent>
        @Suppress("UNCHECKED_CAST")
        val sessions = beh[2] as List<FocusSession>
        @Suppress("UNCHECKED_CAST")
        val historyLogs = beh[3] as List<DailyProgressLog>

        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.now(),
            usageLogs = logs,
            journalEntries = journals,
            behaviorEvents = events,
            stepLogs = listOfNotNull(stepLog),
            focusSessions = sessions,
            streaks = streaks,
            activeRulesCount = rules.size,
            historicalLogs = historyLogs
        )

        HomeUiState(
            isServiceRunning = a11yRunning,
            isFocusActive = timerState == FocusTimerService.TimerState.RUNNING,
            activeRuleCount = rules.size,
            todayScreenTimeMinutes = logs.sumOf { it.totalMinutes },
            todayBlockedCount = logs.sumOf { it.blockedCount },
            todaySteps = report.todayTotalSteps,
            rankTitle = report.rankProgress.currentRank.title,
            totalXp = report.rankProgress.totalXp,
            disciplineScore = report.disciplineScore,
            archetypeTitle = report.archetypeTitle,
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
            healthConnectStepSyncManager.syncRecentDays(2)
        }
    }
}
