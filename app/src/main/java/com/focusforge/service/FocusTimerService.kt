package com.focusforge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.focusforge.MainActivity
import com.focusforge.R
import com.focusforge.data.db.FocusSessionDao
import com.focusforge.domain.engine.UnlockSessionManager
import com.focusforge.domain.model.FocusBlockMode
import com.focusforge.domain.model.FocusType
import com.focusforge.domain.model.SessionStatus
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.domain.timer.AmbientSoundEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/**
 * Foreground service for Focus / Pomodoro / Stopwatch sessions.
 * Updates Room session completion, revokes active app unlock passes when starting,
 * and handles both countdown and count-up Stopwatch modes cleanly.
 */
@AndroidEntryPoint
class FocusTimerService : Service() {

    @Inject lateinit var focusSessionDao: FocusSessionDao
    @Inject lateinit var unlockSessionManager: UnlockSessionManager
    @Inject lateinit var ambientSoundEngine: AmbientSoundEngine

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickJob: Job? = null

    companion object {
        const val CHANNEL_ID = "focusforge_timer"
        const val NOTIFICATION_ID = 1002

        const val ACTION_START = "com.focusforge.TIMER_START"
        const val ACTION_PAUSE = "com.focusforge.TIMER_PAUSE"
        const val ACTION_RESUME = "com.focusforge.TIMER_RESUME"
        const val ACTION_STOP = "com.focusforge.TIMER_STOP"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val EXTRA_FOCUS_TYPE = "focus_type"
        const val EXTRA_PLAN_TITLE = "plan_title"
        const val EXTRA_BLOCK_MODE = "block_mode"
        const val EXTRA_BLOCKED_PACKAGES = "blocked_packages"
        const val EXTRA_AMBIENT_SOUND = "ambient_sound"

        val timerState = MutableStateFlow(TimerState.IDLE)
        val remainingMs = MutableStateFlow(0L)
        val elapsedMs = MutableStateFlow(0L)
        val totalMs = MutableStateFlow(0L)
        val activeFocusType = MutableStateFlow(FocusType.POMODORO)
        val activePlanTitle = MutableStateFlow<String?>(null)
        val activePlanMode = MutableStateFlow(FocusBlockMode.STRICT)
        val activePlanPackagesFlow = MutableStateFlow<Set<String>>(emptySet())

        @Volatile
        var activePlanPackages: Set<String> = emptySet()
            private set

        var isRunning = false
            private set
    }

    enum class TimerState { IDLE, RUNNING, PAUSED, FINISHED }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 25 * 60 * 1000L)
                val type = intent.getStringExtra(EXTRA_FOCUS_TYPE)
                    ?.let { runCatching { FocusType.valueOf(it) }.getOrNull() }
                    ?: FocusType.POMODORO
                val title = intent.getStringExtra(EXTRA_PLAN_TITLE)?.takeIf { it.isNotBlank() }
                val mode = intent.getStringExtra(EXTRA_BLOCK_MODE)
                    ?.let { runCatching { FocusBlockMode.valueOf(it) }.getOrNull() }
                    ?: FocusBlockMode.STRICT
                val packages = intent.getStringArrayListExtra(EXTRA_BLOCKED_PACKAGES)?.toSet() ?: emptySet()
                val sound = intent.getStringExtra(EXTRA_AMBIENT_SOUND)
                    ?.let { runCatching { AmbientSound.valueOf(it) }.getOrNull() }

                startTimer(durationMs, type, title, mode, packages, sound)
            }
            ACTION_PAUSE -> pauseTimer()
            ACTION_RESUME -> resumeTimer()
            ACTION_STOP -> stopTimer(abandoned = activeFocusType.value != FocusType.STOPWATCH)
        }
        return START_STICKY
    }

    private fun startTimer(
        durationMs: Long,
        type: FocusType,
        title: String? = null,
        mode: FocusBlockMode = FocusBlockMode.STRICT,
        packages: Set<String> = emptySet(),
        sound: AmbientSound? = null
    ) {
        unlockSessionManager.revokeAll()
        isRunning = true
        activeFocusType.value = type
        activePlanTitle.value = title
        activePlanMode.value = mode
        activePlanPackages = packages
        activePlanPackagesFlow.value = packages
        if (sound != null && sound != AmbientSound.NONE) {
            ambientSoundEngine.selectSound(sound)
        }
        totalMs.value = if (type == FocusType.STOPWATCH) 0L else durationMs
        remainingMs.value = if (type == FocusType.STOPWATCH) 0L else durationMs
        elapsedMs.value = 0L
        timerState.value = TimerState.RUNNING

        startForeground(NOTIFICATION_ID, buildNotification(title?.let { "$it active" } ?: "Session started"))
        runTicker()
    }

    private fun runTicker() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive && timerState.value == TimerState.RUNNING) {
                delay(1000L)
                if (activeFocusType.value == FocusType.STOPWATCH) {
                    elapsedMs.value += 1000L
                    updateNotification("Stopwatch: ${formatTime(elapsedMs.value)}")
                } else {
                    val next = (remainingMs.value - 1000L).coerceAtLeast(0L)
                    remainingMs.value = next
                    elapsedMs.value += 1000L
                    updateNotification("Remaining: ${formatTime(next)}")
                    if (next == 0L) {
                        completeTimer()
                        break
                    }
                }
            }
        }
    }

    private fun pauseTimer() {
        tickJob?.cancel()
        timerState.value = TimerState.PAUSED
        updateNotification("Paused")
    }

    private fun resumeTimer() {
        timerState.value = TimerState.RUNNING
        runTicker()
    }

    private suspend fun completeTimer() {
        isRunning = false
        timerState.value = TimerState.FINISHED
        activePlanTitle.value = null
        activePlanPackages = emptySet()
        activePlanPackagesFlow.value = emptySet()
        ambientSoundEngine.stop()
        vibrateCompletion()

        withContext(Dispatchers.IO) {
            val active = focusSessionDao.getActiveSession()
            if (active != null) {
                focusSessionDao.updateSession(
                    active.copy(
                        completedMinutes = active.durationMinutes,
                        status = SessionStatus.COMPLETED
                    )
                )
            }
        }

        val doneNotification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Focus Session Complete!")
            .setContentText("Great work. You stayed locked in.")
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID + 1, doneNotification)

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopTimer(abandoned: Boolean) {
        tickJob?.cancel()
        isRunning = false
        ambientSoundEngine.stop()

        val completedMins = (elapsedMs.value / 60_000L).toInt()
        serviceScope.launch(Dispatchers.IO) {
            val active = focusSessionDao.getActiveSession()
            if (active != null) {
                val calcElapsed = maxOf(
                    completedMins,
                    Duration.between(active.startedAt, Instant.now()).toMinutes().toInt()
                )
                val status = if (!abandoned || calcElapsed >= active.durationMinutes && active.durationMinutes > 0) {
                    SessionStatus.COMPLETED
                } else {
                    SessionStatus.ABANDONED
                }
                focusSessionDao.updateSession(
                    active.copy(
                        completedMinutes = calcElapsed,
                        status = status
                    )
                )
            }
        }

        timerState.value = TimerState.IDLE
        remainingMs.value = 0L
        elapsedMs.value = 0L
        totalMs.value = 0L
        activePlanTitle.value = null
        activePlanPackages = emptySet()
        activePlanPackagesFlow.value = emptySet()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun vibrateCompletion() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                mgr.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows remaining time during focus sessions"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusForge Timer")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun formatTime(ms: Long): String {
        val totalSec = ms / 1000
        val min = totalSec / 60
        val sec = totalSec % 60
        return "%02d:%02d".format(min, sec)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        tickJob?.cancel()
        serviceScope.cancel()
        isRunning = false
    }
}
