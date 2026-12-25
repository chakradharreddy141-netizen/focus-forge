package com.focusforge.ui.stats

import com.focusforge.ui.dailyPlan
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.data.db.JournalEntryDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.usage.UsageStatsRepository
import com.focusforge.domain.model.FocusSession
import com.focusforge.domain.model.JournalEntry
import com.focusforge.domain.model.SessionStatus
import com.focusforge.domain.model.UsageLog
import com.focusforge.util.currentDateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DaySummary(
    val date: LocalDate,
    val totalMinutes: Int,
    val blockedCount: Int
)

data class StatsUiState(
    val hasUsagePermission: Boolean = false,
    val isSyncing: Boolean = false,
    val todayLogs: List<UsageLog> = emptyList(),
    val todayTotalMinutes: Int = 0,
    val todayBlockedCount: Int = 0,
    val events: List<com.focusforge.domain.model.BehaviorEvent> = emptyList(),
    val exits: Set<LocalDate> = emptySet(),
    val blockingGoal: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val appAttempts: Map<LocalDate, Map<String, Int>> = emptyMap(),
    val patterns: com.focusforge.domain.analytics.FocusPatterns = com.focusforge.domain.analytics.FocusPatterns(),
    val screenHistory: Map<LocalDate, Int> = emptyMap(),
    val focusHistory: Map<LocalDate, Int> = emptyMap(),
    val weekSummary: List<DaySummary> = emptyList(),
    val weekTotalMinutes: Int = 0,
    val weekBlockedCount: Int = 0,
    val focusSessions: List<FocusSession> = emptyList(),
    val totalFocusMinutes: Int = 0,
    val journalEntries: List<JournalEntry> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val events: com.focusforge.data.db.BehaviorEventDao,
    private val rules: com.focusforge.data.db.BlockRuleDao,
    private val sites: com.focusforge.data.db.BlockedSiteDao,
    private val usageLogDao: UsageLogDao,
    private val focusSessionDao: FocusSessionDao,
    private val journalEntryDao: JournalEntryDao,
    private val usageStatsRepository: UsageStatsRepository
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)

    private val dateLogsFlow = currentDateFlow().flatMapLatest { today ->
        val weekStart = today.minusDays(14)
        combine(
            usageLogDao.getLogsForDate(today),
            usageLogDao.getLogsForRange(weekStart, today)
        ) { todayLogs, weekLogs ->
            Triple(today, todayLogs, weekLogs)
        }
    }

    val uiState: StateFlow<StatsUiState> = combine(
        dateLogsFlow,
        focusSessionDao.getAllSessions(),
        journalEntryDao.getRecentEntries(40),
        combine(_isSyncing, rules.getEnabledRules(), sites.getAllSites()) { busy, apps, web ->
            busy to (apps.isNotEmpty() || web.any { it.isEnabled })
        },
        currentDateFlow().flatMapLatest { day ->
            val zone = java.time.ZoneId.systemDefault()
            combine(events.getEventsSince(day.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()), events.exitTimes()) { rows, times ->
                rows to times.mapTo(mutableSetOf()) { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            }
        }
    ) { (today, todayLogs, weekLogs), sessions, journals, (syncing, rulesEnabled), (recent, exits) ->

        val weekSummary = (0L..6L).map { idx ->
            val date = today.minusDays(6 - idx)
            val dayLogs = weekLogs.filter { it.date == date }
            DaySummary(
                date = date,
                totalMinutes = dayLogs.sumOf { it.totalMinutes },
                blockedCount = dayLogs.sumOf { it.blockedCount }
            )
        }

        val completed = sessions.filter { it.status == SessionStatus.COMPLETED }
        StatsUiState(
            hasUsagePermission = usageStatsRepository.hasUsagePermission(),
            isSyncing = syncing,
            todayLogs = todayLogs.sortedByDescending { it.totalMinutes },
            todayTotalMinutes = todayLogs.sumOf { it.totalMinutes },
            todayBlockedCount = todayLogs.sumOf { it.blockedCount },
            blockingGoal = context.dailyPlan().protectFirst(rulesEnabled),
            today = today, events = recent, exits = exits,
            appAttempts = weekLogs.filter { it.blockedCount > 0 }.groupBy { it.date }
                .mapValues { (_, day) -> day.groupBy { it.appName }.mapValues { (_, rows) -> rows.sumOf { it.blockedCount } } },
            screenHistory = weekLogs.groupBy { it.date }.mapValues { (_, logs) -> logs.sumOf { it.totalMinutes } },
            focusHistory = completed.groupBy { it.startedAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
                .mapValues { (_, sessionsOnDay) -> sessionsOnDay.sumOf { it.completedMinutes } },
            weekSummary = weekSummary,
            weekTotalMinutes = weekSummary.sumOf { it.totalMinutes },
            weekBlockedCount = weekSummary.sumOf { it.blockedCount },
            patterns = com.focusforge.domain.analytics.focusPatterns(today, sessions, recent),
            focusSessions = completed,
            totalFocusMinutes = completed.sumOf { it.completedMinutes },
            journalEntries = journals
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatsUiState()
    )

    init {
        syncUsage()
    }

    fun syncUsage() {
        viewModelScope.launch {
            _isSyncing.value = true
            usageStatsRepository.syncRecentDays(15)
            _isSyncing.value = false
        }
    }

    fun deleteJournalEntry(entry: JournalEntry) {
        viewModelScope.launch {
            journalEntryDao.deleteEntry(entry)
        }
    }
}
