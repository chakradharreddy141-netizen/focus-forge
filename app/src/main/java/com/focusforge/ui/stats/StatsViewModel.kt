package com.focusforge.ui.stats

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
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val weekSummary: List<DaySummary> = emptyList(),
    val weekTotalMinutes: Int = 0,
    val weekBlockedCount: Int = 0,
    val focusSessions: List<FocusSession> = emptyList(),
    val totalFocusMinutes: Int = 0,
    val journalEntries: List<JournalEntry> = emptyList()
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val usageLogDao: UsageLogDao,
    private val focusSessionDao: FocusSessionDao,
    private val journalEntryDao: JournalEntryDao,
    private val usageStatsRepository: UsageStatsRepository
) : ViewModel() {

    private val today = LocalDate.now()
    private val weekStart = today.minusDays(6)
    private val _isSyncing = MutableStateFlow(false)

    val uiState: StateFlow<StatsUiState> = combine(
        usageLogDao.getLogsForDate(today),
        usageLogDao.getLogsForRange(weekStart, today),
        focusSessionDao.getAllSessions(),
        journalEntryDao.getRecentEntries(40),
        _isSyncing
    ) { todayLogs, weekLogs, sessions, journals, syncing ->

        val weekSummary = (0L..6L).map { idx ->
            val date = today.minusDays(6 - idx)
            val dayLogs = weekLogs.filter { it.date == date }
            DaySummary(
                date = date,
                totalMinutes = dayLogs.sumOf { it.totalMinutes },
                blockedCount = dayLogs.sumOf { it.blockedCount }
            )
        }

        StatsUiState(
            hasUsagePermission = usageStatsRepository.hasUsagePermission(),
            isSyncing = syncing,
            todayLogs = todayLogs.sortedByDescending { it.totalMinutes },
            todayTotalMinutes = todayLogs.sumOf { it.totalMinutes },
            todayBlockedCount = todayLogs.sumOf { it.blockedCount },
            weekSummary = weekSummary,
            weekTotalMinutes = weekSummary.sumOf { it.totalMinutes },
            weekBlockedCount = weekSummary.sumOf { it.blockedCount },
            focusSessions = sessions,
            totalFocusMinutes = sessions
                .filter { it.status == SessionStatus.COMPLETED }
                .sumOf { it.completedMinutes },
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
            usageStatsRepository.syncRecentDays(7)
            _isSyncing.value = false
        }
    }

    fun deleteJournalEntry(entry: JournalEntry) {
        viewModelScope.launch {
            journalEntryDao.deleteEntry(entry)
        }
    }
}
