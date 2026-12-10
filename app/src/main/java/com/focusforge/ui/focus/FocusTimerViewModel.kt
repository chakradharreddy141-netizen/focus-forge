package com.focusforge.ui.focus

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusforge.data.db.BehaviorEventDao
import com.focusforge.data.db.FocusPlanDao
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.data.db.UsageLogDao
import com.focusforge.data.prefs.FlipClockDisplayStyle
import com.focusforge.data.prefs.FlipClockFont
import com.focusforge.data.prefs.FlipClockTheme
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.domain.engine.BlockRuleEngine
import com.focusforge.domain.model.*
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.domain.timer.AmbientSoundEngine
import com.focusforge.service.FloatingClockService
import com.focusforge.service.FocusTimerService
import com.focusforge.service.FocusTimerService.TimerState
import com.focusforge.util.DeviceOptimizationHelper
import com.focusforge.util.currentDateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

enum class FlipStageMode(val label: String) {
    CLOCK("Clock"),
    POMODORO("Pomodoro"),
    TIMER("Timer"),
    STOPWATCH("Stopwatch")
}

data class FocusSelectableApp(
    val packageName: String,
    val appName: String,
    val category: AppIntentCategory
)

data class FocusUiState(
    val stageMode: FlipStageMode = FlipStageMode.CLOCK,
    val timerState: TimerState = TimerState.IDLE,
    val remainingMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val totalMs: Long = 0L,
    val selectedMinutes: Int = 25,
    val focusType: FocusType = FocusType.POMODORO,
    val quickBlockMode: FocusBlockMode = FocusBlockMode.FOCUS,
    val activePlanTitle: String? = null,
    val activePlanMode: FocusBlockMode = FocusBlockMode.STRICT,
    val activeShieldedPackagesCount: Int = 0,
    val blockDistractionsDuringFocus: Boolean = true,
    val activeSound: AmbientSound = AmbientSound.NONE,
    val soundVolume: Float = 0.55f,
    val sessionHistory: List<FocusSession> = emptyList(),
    val plans: List<FocusPlan> = emptyList(),
    val installedApps: List<FocusSelectableApp> = emptyList(),
    val dataStreamPoints: List<Int> = emptyList(),
    val todayResistedCount: Int = 0,
    val todayBlockedAttempts: Int = 0,
    val showPlanDialog: Boolean = false,
    val editingPlan: FocusPlan? = null,
    val flipTheme: FlipClockTheme = FlipClockTheme.MIDNIGHT,
    val flipUse24Hour: Boolean = false,
    val flipShowSeconds: Boolean = true,
    val flipShowDate: Boolean = true,
    val flipKeepScreenOn: Boolean = true,
    val flipTickSoundEnabled: Boolean = false,
    val flipDisplayStyle: FlipClockDisplayStyle = FlipClockDisplayStyle.DIGITAL,
    val flipFont: FlipClockFont = FlipClockFont.CLASSIC,
    val flipLandscapeScale: Float = 0.88f,
    val flipBrightness: Float = -1f,
    val flipBurnInProtection: Boolean = true,
    val flipHideNotificationsFullscreen: Boolean = true,
    val flipWorldZones: List<String> = emptyList(),
    val showFlipCustomizer: Boolean = false,
    val showWorldClockModal: Boolean = false,
    val isFullscreenDesk: Boolean = false,
    val isFloatingClockActive: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FocusTimerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val focusSessionDao: FocusSessionDao,
    private val focusPlanDao: FocusPlanDao,
    private val behaviorEventDao: BehaviorEventDao,
    private val usageLogDao: UsageLogDao,
    private val preferences: FocusForgePreferences,
    private val ambientSoundEngine: AmbientSoundEngine
) : ViewModel() {

    private val _stageMode = MutableStateFlow(
        if (FocusTimerService.isRunning) FlipStageMode.POMODORO else FlipStageMode.CLOCK
    )
    private val _selectedMinutes = MutableStateFlow(25)
    private val _focusType = MutableStateFlow(FocusType.POMODORO)
    private val _quickBlockMode = MutableStateFlow(FocusBlockMode.FOCUS)
    private val _installedApps = MutableStateFlow<List<FocusSelectableApp>>(emptyList())
    private val _showPlanDialog = MutableStateFlow(false)
    private val _editingPlan = MutableStateFlow<FocusPlan?>(null)
    private val _showFlipCustomizer = MutableStateFlow(false)
    private val _showWorldClockModal = MutableStateFlow(false)
    private val _isFullscreenDesk = MutableStateFlow(false)
    private var lastFlipSoundMs = 0L

    private data class TimerSnapshot(
        val timerState: TimerState,
        val remainingMs: Long,
        val elapsedMs: Long,
        val totalMs: Long,
        val activePlanTitle: String?
    )

    private data class ServiceExtraSnapshot(
        val activePlanMode: FocusBlockMode,
        val activePlanPackages: Set<String>,
        val quickBlockMode: FocusBlockMode,
        val installedApps: List<FocusSelectableApp>,
        val dialogPair: Pair<Boolean, FocusPlan?>
    )

    private data class FlipUiOverlaySnapshot(
        val stageMode: FlipStageMode,
        val customizerOpen: Boolean,
        val worldModalOpen: Boolean,
        val fullscreenDesk: Boolean,
        val floatingActive: Boolean
    )

    private val timerFlows = combine(
        FocusTimerService.timerState,
        FocusTimerService.remainingMs,
        FocusTimerService.elapsedMs,
        FocusTimerService.totalMs,
        FocusTimerService.activePlanTitle
    ) { state, rem, elapsed, total, title ->
        TimerSnapshot(state, rem, elapsed, total, title)
    }

    private val dialogFlow = combine(_showPlanDialog, _editingPlan) { show, editing -> show to editing }

    private val serviceExtras = combine(
        FocusTimerService.activePlanMode,
        FocusTimerService.activePlanPackagesFlow,
        _quickBlockMode,
        _installedApps,
        dialogFlow
    ) { mode, pkgs, quickMode, apps, dialog ->
        ServiceExtraSnapshot(mode, pkgs, quickMode, apps, dialog)
    }

    private val flipOverlayFlow = combine(
        _stageMode,
        _showFlipCustomizer,
        _showWorldClockModal,
        _isFullscreenDesk,
        FloatingClockService.isShowing
    ) { stage, customizer, worldModal, full, floating ->
        FlipUiOverlaySnapshot(stage, customizer, worldModal, full, floating)
    }

    private val configFlows = combine(
        _selectedMinutes,
        _focusType,
        preferences.settings,
        ambientSoundEngine.activeSound,
        ambientSoundEngine.volume
    ) { mins, type, settings, sound, vol ->
        listOf(mins, type, settings, sound, vol)
    }

    private val todayLogsFlow = currentDateFlow().flatMapLatest { date ->
        usageLogDao.getLogsForDate(date)
    }

    private val dataFlows = combine(
        focusSessionDao.getAllSessions(),
        focusPlanDao.getAllPlans(),
        behaviorEventDao.getRecentEvents(150),
        todayLogsFlow
    ) { sessions, plans, events, todayLogs ->
        listOf(sessions, plans, events, todayLogs)
    }

    val uiState: StateFlow<FocusUiState> = combine(
        timerFlows,
        serviceExtras,
        configFlows,
        dataFlows,
        flipOverlayFlow
    ) { t, ext, c, d, flipUi ->
        val activePkgs = ext.activePlanPackages
        val settings = c[2] as FocusForgeSettings
        @Suppress("UNCHECKED_CAST")
        val sessions = d[0] as List<FocusSession>
        @Suppress("UNCHECKED_CAST")
        val plans = d[1] as List<FocusPlan>
        @Suppress("UNCHECKED_CAST")
        val events = d[2] as List<BehaviorEvent>
        @Suppress("UNCHECKED_CAST")
        val todayLogs = d[3] as List<UsageLog>

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayEvents = events.filter { it.timestamp.atZone(zone).toLocalDate() == today }
        val resisted = todayEvents.count { it.eventType == BehaviorEventType.URGE_RESISTED }
        val unlocked = todayEvents.count { it.eventType == BehaviorEventType.APP_UNLOCKED }
        val blockedAttempts = maxOf(todayLogs.sumOf { it.blockedCount }, resisted + unlocked)

        val buckets = IntArray(8)
        todayEvents.forEach { ev ->
            val hr = ev.timestamp.atZone(zone).hour
            val idx = (hr / 3).coerceIn(0, 7)
            when (ev.eventType) {
                BehaviorEventType.URGE_RESISTED -> buckets[idx] += 2
                BehaviorEventType.APP_UNLOCKED -> buckets[idx] = (buckets[idx] - 1).coerceAtLeast(0)
                BehaviorEventType.BLOCK_ADDED, BehaviorEventType.BLOCK_ENABLED -> buckets[idx] += 1
                else -> Unit
            }
        }
        sessions.filter {
            it.status == SessionStatus.COMPLETED && it.startedAt.atZone(zone).toLocalDate() == today
        }.forEach { sess ->
            val idx = (sess.startedAt.atZone(zone).hour / 3).coerceIn(0, 7)
            buckets[idx] += 3
        }

        FocusUiState(
            stageMode = flipUi.stageMode,
            timerState = t.timerState,
            remainingMs = t.remainingMs,
            elapsedMs = t.elapsedMs,
            totalMs = t.totalMs,
            selectedMinutes = c[0] as Int,
            focusType = c[1] as FocusType,
            quickBlockMode = ext.quickBlockMode,
            activePlanTitle = t.activePlanTitle,
            activePlanMode = ext.activePlanMode,
            activeShieldedPackagesCount = activePkgs.size,
            blockDistractionsDuringFocus = settings.focusBlockDistractions,
            activeSound = c[3] as AmbientSound,
            soundVolume = c[4] as Float,
            sessionHistory = sessions,
            plans = plans,
            installedApps = ext.installedApps,
            dataStreamPoints = buckets.toList(),
            todayResistedCount = resisted,
            todayBlockedAttempts = blockedAttempts,
            showPlanDialog = ext.dialogPair.first,
            editingPlan = ext.dialogPair.second,
            flipTheme = settings.flipTheme,
            flipUse24Hour = settings.flipUse24Hour,
            flipShowSeconds = settings.flipShowSeconds,
            flipShowDate = settings.flipShowDate,
            flipKeepScreenOn = settings.flipKeepScreenOn,
            flipTickSoundEnabled = settings.flipTickSoundEnabled,
            flipDisplayStyle = settings.flipDisplayStyle,
            flipFont = settings.flipFont,
            flipLandscapeScale = settings.flipLandscapeScale,
            flipBrightness = settings.flipBrightness,
            flipBurnInProtection = settings.flipBurnInProtection,
            flipHideNotificationsFullscreen = settings.flipHideNotificationsFullscreen,
            flipWorldZones = settings.flipWorldZones,
            showFlipCustomizer = flipUi.customizerOpen,
            showWorldClockModal = flipUi.worldModalOpen,
            isFullscreenDesk = flipUi.fullscreenDesk,
            isFloatingClockActive = flipUi.floatingActive
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FocusUiState()
    )

    init {
        loadApps()
    }

    private fun loadApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val map = linkedMapOf<String, FocusSelectableApp>()
            resolved.forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                if (pkg == context.packageName) return@forEach
                val label = info.loadLabel(pm)?.toString() ?: pkg
                map[pkg] = FocusSelectableApp(
                    packageName = pkg,
                    appName = label,
                    category = BlockRuleEngine.classifyAppIntent(pkg, label)
                )
            }
            val knownPlatforms = listOf(
                "com.google.android.youtube" to "YouTube",
                "com.instagram.android" to "Instagram",
                "com.twitter.android" to "X",
                "com.facebook.katana" to "Facebook",
                "com.snapchat.android" to "Snapchat",
                "com.reddit.frontpage" to "Reddit"
            )
            for ((pkg, name) in knownPlatforms) {
                if (pkg !in map) {
                    runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        val label = pm.getApplicationLabel(info)?.toString() ?: name
                        map[pkg] = FocusSelectableApp(pkg, label, AppIntentCategory.DISTRACTING)
                    }
                }
            }
            _installedApps.value = map.values.sortedWith(
                compareBy<FocusSelectableApp> { it.category.ordinal }.thenBy { it.appName.lowercase() }
            )
        }
    }

    fun triggerFlipSoundIfEnabled() {
        if (!uiState.value.flipTickSoundEnabled) return
        val now = System.currentTimeMillis()
        // Debounce simultaneous hour+minute flap transitions so only one click fires
        if (now - lastFlipSoundMs < 240L) return
        lastFlipSoundMs = now
        ambientSoundEngine.playFlipClick()
    }

    fun setStageMode(mode: FlipStageMode) {
        _stageMode.value = mode
        when (mode) {
            FlipStageMode.CLOCK -> Unit
            FlipStageMode.POMODORO -> setFocusType(FocusType.POMODORO)
            FlipStageMode.TIMER -> setFocusType(FocusType.TIMER)
            FlipStageMode.STOPWATCH -> setFocusType(FocusType.STOPWATCH)
        }
    }

    fun setMinutes(minutes: Int) {
        _selectedMinutes.value = minutes
    }

    fun setFocusType(type: FocusType) {
        _focusType.value = type
        if (FocusTimerService.timerState.value == TimerState.IDLE ||
            FocusTimerService.timerState.value == TimerState.FINISHED
        ) {
            _selectedMinutes.value = when (type) {
                FocusType.POMODORO -> 25
                FocusType.TIMER -> 45
                FocusType.STOPWATCH -> 0
            }
        }
    }

    fun setQuickBlockMode(mode: FocusBlockMode) { _quickBlockMode.value = mode }
    fun setBlockDistractions(enabled: Boolean) { viewModelScope.launch { preferences.setFocusBlockDistractions(enabled) } }
    fun selectAmbientSound(sound: AmbientSound) { ambientSoundEngine.selectSound(sound) }
    fun setSoundVolume(vol: Float) { ambientSoundEngine.setVolume(vol) }

    fun setFlipTheme(theme: FlipClockTheme) { viewModelScope.launch { preferences.setFlipTheme(theme) } }
    fun setFlipFont(font: FlipClockFont) { viewModelScope.launch { preferences.setFlipFont(font) } }
    fun setFlipDisplayStyle(style: FlipClockDisplayStyle) { viewModelScope.launch { preferences.setFlipDisplayStyle(style) } }
    fun setFlipUse24Hour(use24h: Boolean) { viewModelScope.launch { preferences.setFlipUse24Hour(use24h) } }
    fun setFlipShowSeconds(show: Boolean) { viewModelScope.launch { preferences.setFlipShowSeconds(show) } }
    fun setFlipShowDate(show: Boolean) { viewModelScope.launch { preferences.setFlipShowDate(show) } }
    fun setFlipKeepScreenOn(keep: Boolean) { viewModelScope.launch { preferences.setFlipKeepScreenOn(keep) } }
    fun setFlipTickSoundEnabled(enabled: Boolean) { viewModelScope.launch { preferences.setFlipTickSoundEnabled(enabled) } }
    fun setFlipLandscapeScale(scale: Float) { viewModelScope.launch { preferences.setFlipLandscapeScale(scale) } }
    fun setFlipBrightness(brightness: Float) { viewModelScope.launch { preferences.setFlipBrightness(brightness) } }
    fun setFlipBurnInProtection(enabled: Boolean) { viewModelScope.launch { preferences.setFlipBurnInProtection(enabled) } }
    fun setFlipHideNotificationsFullscreen(enabled: Boolean) { viewModelScope.launch { preferences.setFlipHideNotificationsFullscreen(enabled) } }

    fun cycleFlipTheme() {
        val entries = FlipClockTheme.entries
        val next = entries[(entries.indexOf(uiState.value.flipTheme) + 1) % entries.size]
        setFlipTheme(next)
    }

    fun toggleWorldZone(zoneId: String) {
        viewModelScope.launch {
            val current = uiState.value.flipWorldZones.toMutableList()
            if (zoneId in current) current.remove(zoneId) else current.add(zoneId)
            preferences.setFlipWorldZones(current)
        }
    }

    fun openFlipCustomizer() { _showFlipCustomizer.value = true }
    fun closeFlipCustomizer() { _showFlipCustomizer.value = false }
    fun openWorldClockModal() { _showWorldClockModal.value = true }
    fun closeWorldClockModal() { _showWorldClockModal.value = false }
    fun setFullscreenDesk(enabled: Boolean) { _isFullscreenDesk.value = enabled }

    fun toggleFloatingClock() {
        if (!DeviceOptimizationHelper.canDrawOverlays(context)) {
            DeviceOptimizationHelper.openOverlaySettings(context)
            return
        }
        val active = FloatingClockService.isShowing.value
        val palette = FlipClockPalette.from(uiState.value.flipTheme)
        val intent = Intent(context, FloatingClockService::class.java).apply {
            action = if (active) FloatingClockService.ACTION_STOP else FloatingClockService.ACTION_START
            putExtra(FloatingClockService.EXTRA_USE_24H, uiState.value.flipUse24Hour)
            putExtra(FloatingClockService.EXTRA_BG_COLOR, palette.background.copy(alpha = 0.94f).toArgb())
            putExtra(FloatingClockService.EXTRA_CARD_COLOR, palette.cardTop.toArgb())
            putExtra(FloatingClockService.EXTRA_DIGIT_COLOR, palette.digitColor.toArgb())
            putExtra(FloatingClockService.EXTRA_SUBTLE_COLOR, palette.subtleText.toArgb())
        }
        context.startService(intent)
    }

    fun openNewPlanDialog() {
        _editingPlan.value = null
        _showPlanDialog.value = true
    }

    fun openEditPlanDialog(plan: FocusPlan) {
        _editingPlan.value = plan
        _showPlanDialog.value = true
    }

    fun closePlanDialog() {
        _showPlanDialog.value = false
        _editingPlan.value = null
    }

    fun savePlan(
        existing: FocusPlan?,
        title: String,
        emoji: String,
        isPomodoro: Boolean,
        durationMinutes: Int,
        startTime: LocalTime?,
        endTime: LocalTime?,
        daysOfWeek: Set<DayOfWeek>,
        blockMode: FocusBlockMode,
        blockedPackages: List<String>,
        ambientSound: AmbientSound
    ) {
        val cleanTitle = title.trim().ifBlank { "Silence Session" }
        viewModelScope.launch {
            val plan = FocusPlan(
                id = existing?.id ?: 0,
                title = cleanTitle,
                emoji = emoji,
                isPomodoro = isPomodoro,
                durationMinutes = durationMinutes.coerceIn(5, 180),
                startTime = startTime,
                endTime = endTime,
                daysOfWeek = daysOfWeek,
                blockMode = blockMode,
                blockedPackages = blockedPackages,
                ambientSound = ambientSound.name,
                isEnabled = existing?.isEnabled ?: true
            )
            if (existing != null) focusPlanDao.updatePlan(plan) else focusPlanDao.insertPlan(plan)
            closePlanDialog()
        }
    }

    fun createStarterPlan(title: String, emoji: String, minutes: Int, mode: FocusBlockMode, sound: AmbientSound) {
        viewModelScope.launch {
            val distractingDefaults = _installedApps.value
                .filter { it.category == AppIntentCategory.DISTRACTING }
                .map { it.packageName }
            focusPlanDao.insertPlan(
                FocusPlan(
                    title = title,
                    emoji = emoji,
                    isPomodoro = minutes == 25,
                    durationMinutes = minutes,
                    startTime = null,
                    endTime = null,
                    daysOfWeek = emptySet(),
                    blockMode = mode,
                    blockedPackages = distractingDefaults,
                    ambientSound = sound.name,
                    isEnabled = true
                )
            )
        }
    }

    fun togglePlanEnabled(plan: FocusPlan) {
        viewModelScope.launch { focusPlanDao.updatePlan(plan.copy(isEnabled = !plan.isEnabled)) }
    }

    fun deletePlan(plan: FocusPlan) {
        viewModelScope.launch { focusPlanDao.deletePlan(plan) }
    }

    fun startPlan(plan: FocusPlan) {
        val type = if (plan.isPomodoro) FocusType.POMODORO else FocusType.TIMER
        val sound = runCatching { AmbientSound.valueOf(plan.ambientSound) }.getOrDefault(AmbientSound.NONE)
        val durationMin = if (plan.startTime != null && plan.endTime != null) {
            val startMin = plan.startTime.hour * 60 + plan.startTime.minute
            val endMin = plan.endTime.hour * 60 + plan.endTime.minute
            val diff = if (endMin > startMin) endMin - startMin else (24 * 60 - startMin + endMin)
            diff.coerceIn(5, 240)
        } else {
            plan.durationMinutes
        }
        _stageMode.value = if (type == FocusType.POMODORO) FlipStageMode.POMODORO else FlipStageMode.TIMER
        _focusType.value = type
        _selectedMinutes.value = durationMin
        _quickBlockMode.value = plan.blockMode
        launchServiceStart(
            durationMs = durationMin * 60_000L,
            type = type,
            title = "${plan.emoji} ${plan.title}",
            mode = plan.blockMode,
            packages = plan.blockedPackages,
            sound = sound
        )
        viewModelScope.launch {
            focusSessionDao.insertSession(
                FocusSession(type = type, durationMinutes = durationMin, startedAt = Instant.now())
            )
        }
    }

    fun startTimer() {
        if (_stageMode.value == FlipStageMode.CLOCK) {
            setStageMode(FlipStageMode.POMODORO)
        }
        val durationMs = _selectedMinutes.value * 60 * 1000L
        launchServiceStart(
            durationMs = durationMs,
            type = _focusType.value,
            title = null,
            mode = _quickBlockMode.value,
            packages = emptyList(),
            sound = ambientSoundEngine.activeSound.value
        )
        viewModelScope.launch {
            focusSessionDao.insertSession(
                FocusSession(type = _focusType.value, durationMinutes = _selectedMinutes.value, startedAt = Instant.now())
            )
        }
    }

    private fun launchServiceStart(
        durationMs: Long,
        type: FocusType,
        title: String?,
        mode: FocusBlockMode,
        packages: List<String>,
        sound: AmbientSound
    ) {
        val intent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_START
            putExtra(FocusTimerService.EXTRA_DURATION_MS, durationMs)
            putExtra(FocusTimerService.EXTRA_FOCUS_TYPE, type.name)
            if (title != null) putExtra(FocusTimerService.EXTRA_PLAN_TITLE, title)
            putExtra(FocusTimerService.EXTRA_BLOCK_MODE, mode.name)
            putStringArrayListExtra(FocusTimerService.EXTRA_BLOCKED_PACKAGES, ArrayList(packages))
            putExtra(FocusTimerService.EXTRA_AMBIENT_SOUND, sound.name)
        }
        context.startForegroundService(intent)
    }

    fun pauseTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_PAUSE)
        )
    }

    fun resumeTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_RESUME)
        )
    }

    fun stopTimer() {
        context.startForegroundService(
            Intent(context, FocusTimerService::class.java).setAction(FocusTimerService.ACTION_STOP)
        )
    }
}
