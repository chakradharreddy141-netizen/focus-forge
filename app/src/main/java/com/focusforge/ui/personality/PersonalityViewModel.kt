package com.focusforge.ui.personality

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.*
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.usage.HealthConnectStepSyncManager
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.analytics.PersonalityAnalysisReport
import com.focusforge.domain.analytics.PersonalityAnalyzer
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.service.BlockForegroundService
import com.focusforge.util.DeviceOptimizationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class PersonalityUiState(
    val report: PersonalityAnalysisReport? = null,
    val analysisCadenceDaily: Boolean = true,
    val hasActivityPermission: Boolean = true,
    val healthConnectStatus: HealthConnectStepSyncManager.Status = HealthConnectStepSyncManager.Status.UNAVAILABLE,
    val hasHealthConnectStepsPermission: Boolean = false,
    val recentEvents: List<BehaviorEvent> = emptyList(),
    val isRefreshing: Boolean = false
)

@HiltViewModel
class PersonalityViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usageLogDao: UsageLogDao,
    private val journalEntryDao: JournalEntryDao,
    private val behaviorEventDao: BehaviorEventDao,
    private val dailyStepLogDao: DailyStepLogDao,
    private val focusSessionDao: FocusSessionDao,
    private val streakDao: StreakDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository,
    val healthConnectStepSyncManager: HealthConnectStepSyncManager
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    private val _permissionTick = MutableStateFlow(0)
    private val _hcPermissionGranted = MutableStateFlow(false)

    private val dbInputs = combine(
        usageLogDao.getLogsForRange(LocalDate.now().minusDays(6), LocalDate.now()),
        journalEntryDao.getRecentEntries(100),
        behaviorEventDao.getRecentEvents(250),
        dailyStepLogDao.getLogsForRange(LocalDate.now().minusDays(6), LocalDate.now()),
        focusSessionDao.getAllSessions()
    ) { usageLogs, journals, events, stepLogs, sessions ->
        listOf(usageLogs, journals, events, stepLogs, sessions)
    }

    private val syncFlags = combine(
        _isRefreshing,
        _permissionTick,
        _hcPermissionGranted
    ) { refreshing, tick, hcGranted ->
        Triple(refreshing, tick, hcGranted)
    }

    val uiState: StateFlow<PersonalityUiState> = combine(
        dbInputs,
        streakDao.getAllStreaks(),
        preferences.settings,
        syncFlags
    ) { dbArr, streaks, settings, flags ->
        @Suppress("UNCHECKED_CAST")
        val usageLogs = dbArr[0] as List<com.focusforge.domain.model.UsageLog>
        @Suppress("UNCHECKED_CAST")
        val journals = dbArr[1] as List<com.focusforge.domain.model.JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val events = dbArr[2] as List<BehaviorEvent>
        @Suppress("UNCHECKED_CAST")
        val stepLogs = dbArr[3] as List<com.focusforge.domain.model.DailyStepLog>
        @Suppress("UNCHECKED_CAST")
        val sessions = dbArr[4] as List<com.focusforge.domain.model.FocusSession>

        val today = LocalDate.now()
        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.now(),
            usageLogs = usageLogs,
            journalEntries = journals,
            behaviorEvents = events,
            stepLogs = stepLogs,
            focusSessions = sessions,
            streaks = streaks
        )

        PersonalityUiState(
            report = report,
            analysisCadenceDaily = settings.analysisCadenceDaily,
            hasActivityPermission = DeviceOptimizationHelper.hasActivityRecognitionPermission(context),
            healthConnectStatus = healthConnectStepSyncManager.getStatus(),
            hasHealthConnectStepsPermission = flags.third,
            recentEvents = events.take(20),
            isRefreshing = flags.first
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PersonalityUiState()
    )

    init {
        refreshAnalysis()
    }

    fun setAnalysisCadenceDaily(daily: Boolean) {
        viewModelScope.launch {
            preferences.setAnalysisCadenceDaily(daily)
        }
    }

    fun refreshPermissionState() {
        _permissionTick.value++
        runCatching {
            context.startForegroundService(Intent(context, BlockForegroundService::class.java))
        }
        refreshAnalysis()
    }

    fun refreshAnalysis() {
        viewModelScope.launch {
            _isRefreshing.value = true
            usageStatsRepository.syncRecentDays(7)
            val hcPerm = healthConnectStepSyncManager.hasStepReadPermission()
            _hcPermissionGranted.value = hcPerm
            if (hcPerm) {
                healthConnectStepSyncManager.syncRecentDays(7)
            }
            _permissionTick.value++
            _isRefreshing.value = false
        }
    }
}
