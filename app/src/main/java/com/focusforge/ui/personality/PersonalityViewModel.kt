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
import com.focusforge.domain.analytics.RankSystem
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.DailyProgressLog
import com.focusforge.domain.model.DailyStepLog
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.JournalEntry
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.service.BlockForegroundService
import com.focusforge.util.DeviceOptimizationHelper
import com.focusforge.util.currentDateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val record: com.focusforge.domain.analytics.PracticeRecord? = null,
    val windowEvents: List<BehaviorEvent> = emptyList(),
    val redirectsOnly: Boolean = false,
    val recentEvents: List<BehaviorEvent> = emptyList(),
    val review: com.focusforge.domain.analytics.ChoiceReview? = null,
    val isRefreshing: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PersonalityViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usageLogDao: UsageLogDao,
    private val journalEntryDao: JournalEntryDao,
    private val behaviorEventDao: BehaviorEventDao,
    private val dailyStepLogDao: DailyStepLogDao,
    private val focusSessionDao: FocusSessionDao,
    private val streakDao: StreakDao,
    private val blockRuleDao: BlockRuleDao,
    private val dailyProgressLogDao: DailyProgressLogDao,
    private val preferences: FocusForgePreferences,
    private val usageStatsRepository: UsageStatsRepository,
    val healthConnectStepSyncManager: HealthConnectStepSyncManager
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    private val _permissionTick = MutableStateFlow(0)
    private val _hcPermissionGranted = MutableStateFlow(false)

    private val dateRangeLogsFlow = currentDateFlow().flatMapLatest { today ->
        val weekStart = today.minusDays(6)
        combine(
            usageLogDao.getLogsForRange(weekStart, today),
            dailyStepLogDao.getLogsForRange(weekStart, today)
        ) { usageLogs, stepLogs ->
            usageLogs to stepLogs
        }
    }

    private val dbInputs = combine(
        dateRangeLogsFlow,
        journalEntryDao.getRecentEntries(100),
        currentDateFlow().flatMapLatest { day ->
            behaviorEventDao.getEventsSince(day.minusDays(29).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        },
        focusSessionDao.getAllSessions()
    ) { rangeLogs, journals, events, sessions ->
        listOf(rangeLogs.first, journals, events, rangeLogs.second, sessions)
    }

    private val progressionInputs = combine(
        streakDao.getAllStreaks(),
        blockRuleDao.getEnabledRules(),
        dailyProgressLogDao.getAllLogs(),
        preferences.settings
    ) { streaks, rules, history, settings ->
        listOf(streaks, rules, history, settings)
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
        progressionInputs,
        syncFlags
    ) { dbArr, progArr, flags ->
        @Suppress("UNCHECKED_CAST")
        val usageLogs = dbArr[0] as List<UsageLog>
        @Suppress("UNCHECKED_CAST")
        val journals = dbArr[1] as List<JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val events = dbArr[2] as List<BehaviorEvent>
        @Suppress("UNCHECKED_CAST")
        val stepLogs = dbArr[3] as List<DailyStepLog>
        @Suppress("UNCHECKED_CAST")
        val sessions = dbArr[4] as List<FocusSession>

        @Suppress("UNCHECKED_CAST")
        val streaks = progArr[0] as List<Streak>
        @Suppress("UNCHECKED_CAST")
        val activeRules = progArr[1] as List<com.focusforge.domain.model.BlockRule>
        @Suppress("UNCHECKED_CAST")
        val historyLogs = progArr[2] as List<DailyProgressLog>
        val settings = progArr[3] as com.focusforge.data.prefs.FocusForgeSettings

        val today = LocalDate.now()
        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.now(),
            usageLogs = usageLogs,
            journalEntries = journals,
            behaviorEvents = events,
            stepLogs = stepLogs,
            focusSessions = sessions,
            streaks = streaks,
            activeRulesCount = activeRules.size,
            historicalLogs = historyLogs
        )

        PersonalityUiState(
            report = report,
            analysisCadenceDaily = settings.analysisCadenceDaily,
            hasActivityPermission = DeviceOptimizationHelper.hasActivityRecognitionPermission(context),
            healthConnectStatus = healthConnectStepSyncManager.getStatus(),
            hasHealthConnectStepsPermission = flags.third,
            redirectsOnly = settings.instantFeatureBlock && activeRules.isNotEmpty() && activeRules.all {
                it.blockType == com.focusforge.domain.model.BlockType.FEATURE_ONLY && !it.isStrictMode && !it.isNuclearMode
            },
            windowEvents = events,
            record = com.focusforge.domain.analytics.practiceRecord(today, sessions, events),
            recentEvents = events.take(20),
            review = com.focusforge.domain.analytics.choiceReview(today, events),
            isRefreshing = flags.first
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PersonalityUiState()
    )

    init {
        viewModelScope.launch {
            uiState.mapNotNull { it.report?.todayProgressLog }.distinctUntilChanged().collect { todayLog ->
                dailyProgressLogDao.recordProgress(todayLog)
            }
        }
        refreshAnalysis()
    }

    fun setAnalysisCadenceDaily(daily: Boolean) {
        viewModelScope.launch {
            preferences.setAnalysisCadenceDaily(daily)
        }
    }

    fun claimOfflineQuest(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val today = LocalDate.now()
            val currentReport = uiState.value.report
            val existing = dailyProgressLogDao.getForDate(today)
            val baseLog = currentReport?.todayProgressLog?.takeIf { it.date == today } ?: existing ?: DailyProgressLog(date = today)
            val updatedBreakdown = RankSystem.calculateDailyXp(
                steps = baseLog.steps,
                screenMinutes = baseLog.screenMinutes,
                resistedCount = baseLog.resistedCount,
                unlockedCount = baseLog.unlockedCount,
                clearedRulesCount = currentReport?.unblockOrClearCountToday ?: 0,
                activeRulesCount = maxOf(currentReport?.blockAdditionsToday ?: 0, 1),
                focusMinutes = baseLog.focusMinutes,
                offlineQuestNote = clean,
                priorFocusDays = if (RankSystem.QUEST_RHYTHM_WEEK in baseLog.completedQuestIds) 2 else 0,
                returnedToFocus = RankSystem.QUEST_RETURN in baseLog.completedQuestIds
            )
            val priorXp = dailyProgressLogDao.getAllLogsAscOnce()
                .filter { it.date != today }
                .sumOf { it.totalXpEarnedToday }
            val newRank = RankSystem.rankForXp(priorXp + maxOf(updatedBreakdown.totalXp, existing?.totalXpEarnedToday ?: 0))
            dailyProgressLogDao.recordProgress(
                baseLog.copy(
                    baseXp = updatedBreakdown.baseXp,
                    questXp = updatedBreakdown.questXp,
                    totalXpEarnedToday = updatedBreakdown.totalXp,
                    completedQuestIds = updatedBreakdown.completedQuestIds,
                    offlineQuestNote = clean,
                    rankTitleAtEnd = newRank.currentRank.title
                ), editingNote = true
            )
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
