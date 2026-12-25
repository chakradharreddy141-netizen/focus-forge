package com.focusforge.ui.home

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BehaviorEventDao
import com.focusforge.data.db.BlockRuleDao
import com.focusforge.data.db.BlockedSiteDao
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.data.db.DailyProgressLogDao
import com.focusforge.data.db.DailyStepLogDao
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.data.db.JournalEntryDao
import com.focusforge.data.db.StreakDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.data.usage.HealthConnectStepSyncManager
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.analytics.PersonalityAnalyzer
import com.focusforge.domain.model.BehaviorEvent
import com.focusforge.domain.model.DailyProgressLog
import com.focusforge.domain.model.DailyStepLog
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.JournalEntry
import com.focusforge.domain.model.SessionStatus
import com.focusforge.domain.model.Streak
import com.focusforge.domain.model.UsageLog
import com.focusforge.service.BlockAccessibilityService
import com.focusforge.service.FocusTimerService
import com.focusforge.service.FocusTimerService.TimerState
import com.focusforge.util.currentDateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

data class HomeUiState(
    val isServiceRunning: Boolean = false,
    val isFocusActive: Boolean = false,
    val activeTimerState: TimerState = TimerState.IDLE,
    val activeFocusType: FocusType = FocusType.POMODORO,
    val activeRemainingMs: Long = 0L,
    val activeElapsedMs: Long = 0L,
    val activeTotalMs: Long = 0L,
    val activePlanTitle: String? = null,
    val activeRuleCount: Int = 0,
    val rules: List<com.focusforge.domain.model.BlockRule> = emptyList(),
    val extraNight: String? = null,
    val events: List<BehaviorEvent> = emptyList(),
    val acceptsPasses: Boolean = false,
    val todayFocusMinutes: Int = 0,
    val totalCompletedFocusMinutes: Int = 0,
    val todayIntention: String = "",
    val hasUsagePermission: Boolean = false,
    val todayScreenTimeMinutes: Int = 0,
    val todayBlockedCount: Int = 0,
    val todaySteps: Int = 0,
    val rank: com.focusforge.domain.analytics.RankProgress = com.focusforge.domain.analytics.RankSystem.rankForXp(0),
    val earnedToday: Int = 0,
    val today: LocalDate = LocalDate.now(),
    val week: Map<LocalDate, Int> = emptyMap(),
    val lastSessionId: Long = 0,
    val lastSessionMinutes: Int = 0,
    val medalDays: Int = 0,
    val loaded: Boolean = false,
    val disciplineScore: Int = 75,
    val archetypeTitle: String = "Fresh Day",
    val activeStreaks: List<Streak> = emptyList(),
    val topBlockedApps: List<UsageLog> = emptyList(),
    val bedtimeEnabled: Boolean = false
)

private data class LiveTimerSnapshot(
    val state: TimerState,
    val remainingMs: Long,
    val elapsedMs: Long,
    val totalMs: Long,
    val title: String?,
    val type: FocusType
)

private data class CoreHomeSnapshot(
    val isServiceRunning: Boolean,
    val ruleCount: Int,
    val rules: List<com.focusforge.domain.model.BlockRule>,
    val acceptsPasses: Boolean,
    val streaks: List<Streak>,
    val todayLogs: Triple<LocalDate, List<UsageLog>, DailyStepLog?>,
    val settings: FocusForgeSettings
)

private data class BehaviorHomeSnapshot(
    val journals: List<JournalEntry>,
    val events: List<BehaviorEvent>,
    val sessions: List<FocusSession>,
    val totals: Map<LocalDate, Int>,
    val medalDays: Int,
    val historyLogs: List<DailyProgressLog>
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val blockRuleDao: BlockRuleDao,
    private val passes: com.focusforge.domain.engine.UnlockSessionManager,
    private val blockedSiteDao: BlockedSiteDao,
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

    fun activePasses() = passes.currentPasses()
    fun endPass(pass: com.focusforge.domain.engine.UnlockSessionManager.Pass) = passes.end(pass)

    private val todayDataFlow = currentDateFlow().flatMapLatest { today ->
        combine(
            usageLogDao.getLogsForDate(today),
            dailyStepLogDao.observeForDate(today)
        ) { logs, stepLog ->
            Triple(today, logs, stepLog)
        }
    }

    private val liveTimerFlow = combine(
        combine(
            FocusTimerService.timerState,
            FocusTimerService.remainingMs,
            FocusTimerService.elapsedMs
        ) { state, rem, elapsed -> Triple(state, rem, elapsed) },
        combine(
            FocusTimerService.totalMs,
            FocusTimerService.activePlanTitle,
            FocusTimerService.activeFocusType
        ) { total, title, type -> Triple(total, title, type) }
    ) { left, right ->
        LiveTimerSnapshot(
            state = left.first,
            remainingMs = left.second,
            elapsedMs = left.third,
            totalMs = right.first,
            title = right.second,
            type = right.third
        )
    }

    private val coreSignals = combine(
        combine(
            BlockAccessibilityService.isRunningFlow,
            combine(blockRuleDao.getEnabledRules(), blockedSiteDao.getAllSites(), preferences.settings) { rules, sites, config ->
                val hasChallenge = rules.any { !it.isStrictMode && !it.isNuclearMode &&
                    it.unlockChallenge != com.focusforge.domain.model.UnlockChallenge.NONE &&
                    (it.blockType != com.focusforge.domain.model.BlockType.FEATURE_ONLY || !config.instantFeatureBlock)
                } || sites.any { it.isEnabled && !it.isStrictMode && !it.isNuclearMode }
                Triple(rules.size + sites.count { it.isEnabled }, hasChallenge, rules)
            }
        ) { running, rules -> running to rules },
        combine(
            streakDao.getActiveStreaks(),
            todayDataFlow,
            preferences.settings
        ) { streaks, todayLogs, settings -> Triple(streaks, todayLogs, settings) }
    ) { left, right ->
        CoreHomeSnapshot(
            isServiceRunning = left.first,
            ruleCount = left.second.first,
            rules = left.second.third,
            acceptsPasses = left.second.second,
            streaks = right.first,
            todayLogs = right.second,
            settings = right.third
        )
    }

    private val behaviorSignals = combine(
        journalEntryDao.getRecentEntries(40),
        currentDateFlow().flatMapLatest { day ->
            behaviorEventDao.getEventsSince(day.minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        },
        focusSessionDao.getAllSessions(),
        combine(dailyProgressLogDao.getAllLogs(), behaviorEventDao.exitTimes()) { history, exits -> history to exits }
    ) { journals, events, sessions, (historyLogs, exits) ->
        val zone = ZoneId.systemDefault()
        val rewards = context.getSharedPreferences("quick-study", 0)
        val previousDays = rewards.getInt("medalDays", 0)
        val totals = sessions.filter { it.status == SessionStatus.COMPLETED }
            .groupBy { it.startedAt.atZone(ZoneId.systemDefault()).toLocalDate() }
            .mapValues { (_, group) -> group.sumOf { it.completedMinutes } }
        val dates = exits.mapTo(mutableSetOf()) { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val days = maxOf(previousDays, com.focusforge.domain.analytics.practiceDays(LocalDate.now(), totals, dates,
            com.focusforge.ui.reportDays(rewards)).all.size)
        if (days > previousDays) rewards.edit().putInt("medalDays", days).apply()
        BehaviorHomeSnapshot(journals, events, sessions, totals, days, historyLogs)
    }

    val uiState: StateFlow<HomeUiState> = combine(coreSignals, behaviorSignals) { core, beh ->
        val today = core.todayLogs.first
        val logs = core.todayLogs.second
        val stepLog = core.todayLogs.third
        val zone = ZoneId.systemDefault()

        val report = PersonalityAnalyzer.analyze(
            today = today,
            nowTime = LocalTime.now(),
            usageLogs = logs,
            journalEntries = beh.journals,
            behaviorEvents = beh.events,
            stepLogs = listOfNotNull(stepLog),
            focusSessions = beh.sessions,
            streaks = core.streaks,
            activeRulesCount = core.ruleCount,
            historicalLogs = beh.historyLogs
        )

        val last = beh.historyLogs.firstOrNull { it.date == today }
        if (report.dailyXp.totalXp > (last?.totalXpEarnedToday ?: 0)) {
            dailyProgressLogDao.recordProgress(report.todayProgressLog)
        }

        val completedSessions = beh.sessions.filter { it.status == SessionStatus.COMPLETED }
        val recent = completedSessions.maxByOrNull { it.id }
        val todayFocusMins = beh.totals[today] ?: 0
        val totalFocusMins = completedSessions.sumOf { it.completedMinutes }

        val activeIntention = if (core.settings.todayIntentionDate == today.toString()) {
            core.settings.todayIntention
        } else {
            ""
        }

        HomeUiState(
            isServiceRunning = core.isServiceRunning,
            activeRuleCount = core.ruleCount,
            events = beh.events, rules = core.rules,
            extraNight = core.settings.run { if (bedtimeEnabled)
                "%02d:%02d–%02d:%02d".format(bedtimeStartHour, bedtimeStartMinute, bedtimeEndHour, bedtimeEndMinute) else null },
            acceptsPasses = core.acceptsPasses,
            todayFocusMinutes = todayFocusMins,
            totalCompletedFocusMinutes = totalFocusMins,
            todayIntention = activeIntention,
            hasUsagePermission = usageStatsRepository.hasUsagePermission(),
            todayScreenTimeMinutes = logs.sumOf { it.totalMinutes },
            todayBlockedCount = logs.sumOf { it.blockedCount },
            todaySteps = report.todayTotalSteps,
            rank = report.rankProgress,
            earnedToday = report.dailyXp.totalXp,
            today = today, week = beh.totals,
            lastSessionId = recent?.id ?: 0,
            lastSessionMinutes = recent?.takeIf { it.startedAt.atZone(zone).toLocalDate() == today }?.completedMinutes ?: 0,
            medalDays = beh.medalDays, loaded = true,
            disciplineScore = report.disciplineScore,
            archetypeTitle = report.archetypeTitle,
            activeStreaks = core.streaks,
            topBlockedApps = logs.filter { it.blockedCount > 0 }.sortedByDescending { it.blockedCount }.take(5),
            bedtimeEnabled = core.settings.bedtimeEnabled
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)
        // A timer tick only updates the clock. Rank history changes independently.
        .combine(liveTimerFlow) { state, timer ->
            state.copy(
                isFocusActive = timer.state == TimerState.RUNNING,
                activeTimerState = timer.state,
                activeFocusType = timer.type,
                activeRemainingMs = timer.remainingMs,
                activeElapsedMs = timer.elapsedMs,
                activeTotalMs = timer.totalMs,
                activePlanTitle = timer.title,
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

    fun setTodayIntention(intention: String) {
        viewModelScope.launch {
            preferences.setTodayIntention(intention, LocalDate.now().toString())
        }
    }

    fun startStudy(minutes: Int): Boolean {
        if (minutes !in setOf(5, 10, 15, 25, 50)) return false
        val intent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_START
            putExtra(FocusTimerService.EXTRA_DURATION_MS, minutes * 60_000L)
            putExtra(FocusTimerService.EXTRA_FOCUS_TYPE, FocusType.TIMER.name)
            putExtra(FocusTimerService.EXTRA_BLOCK_MODE, FocusBlockMode.FOCUS.name)
            putExtra(FocusTimerService.EXTRA_PLAN_TITLE, if (minutes == 5) "Quick start" else "Focus session")
        }
        return runCatching { context.startForegroundService(intent) != null }.getOrDefault(false)
    }

    fun pauseActiveFocus() = sendTimerAction(FocusTimerService.ACTION_PAUSE)
    fun resumeActiveFocus() = sendTimerAction(FocusTimerService.ACTION_RESUME)
    fun finishEarlyActiveFocus() = sendTimerAction(FocusTimerService.ACTION_FINISH_EARLY)
    fun stopActiveFocus() = sendTimerAction(FocusTimerService.ACTION_STOP)

    private fun sendTimerAction(actionName: String) {
        runCatching {
            context.startForegroundService(
                Intent(context, FocusTimerService::class.java).setAction(actionName)
            )
        }
    }
}
