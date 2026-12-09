package com.focusforge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.focusforge.MainActivity
import com.focusforge.R
import com.focusforge.data.db.DailyStepLogDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.model.DailyStepLog
import com.focusforge.util.DeviceOptimizationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * Persistent foreground service to keep FocusForge alive across aggressive OEM battery managers.
 * Also passively aggregates hardware step-counter deltas into DailyStepLog when permitted.
 */
@AndroidEntryPoint
class BlockForegroundService : Service(), SensorEventListener {

    @Inject lateinit var dailyStepLogDao: DailyStepLogDao
    @Inject lateinit var preferences: FocusForgePreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sensorManager: SensorManager? = null
    private var stepListenerRegistered = false
    private var lastSavedAtMs = 0L

    companion object {
        const val CHANNEL_ID = "focusforge_active"
        const val NOTIFICATION_ID = 1001
        var isRunning = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        registerStepCounterIfPermitted()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!stepListenerRegistered) {
            registerStepCounterIfPermitted()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        if (stepListenerRegistered) {
            sensorManager?.unregisterListener(this)
            stepListenerRegistered = false
        }
        serviceScope.cancel()
    }

    private fun registerStepCounterIfPermitted() {
        if (!DeviceOptimizationHelper.hasActivityRecognitionPermission(this)) return
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        sensorManager = sm
        stepListenerRegistered = sm.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val rawSteps = event?.values?.firstOrNull() ?: return
        val now = System.currentTimeMillis()
        if (now - lastSavedAtMs < 4000L) return
        lastSavedAtMs = now

        serviceScope.launch {
            val today = LocalDate.now()
            val todayStr = today.toString()
            val prefs = preferences.getSnapshot()
            val prevRaw = prefs.lastStepCounterRaw
            val prevDate = prefs.lastStepCounterDate

            val delta = when {
                prevRaw < 0f -> 0
                rawSteps < prevRaw -> rawSteps.toInt().coerceAtLeast(0) // device rebooted
                prevDate != todayStr -> 0
                else -> (rawSteps - prevRaw).toInt().coerceIn(0, 25_000)
            }

            if (delta > 0) {
                val existing = dailyStepLogDao.getForDate(today)
                val updatedTotal = (existing?.totalSteps ?: 0) + delta
                dailyStepLogDao.upsert(
                    DailyStepLog(
                        date = today,
                        totalSteps = updatedTotal,
                        challengeSteps = existing?.challengeSteps ?: 0
                    )
                )
            }
            preferences.setStepCounterState(rawSteps, todayStr)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FocusForge Protection",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps FocusForge protection running reliably in the background"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusForge is active")
            .setContentText("Protecting your attention in the background")
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
