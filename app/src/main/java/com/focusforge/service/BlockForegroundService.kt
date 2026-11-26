package com.focusforge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.focusforge.MainActivity
import com.focusforge.R
import dagger.hilt.android.AndroidEntryPoint

/**
 * Persistent foreground service to keep FocusForge alive across aggressive OEM battery managers.
 * Shows a low-priority persistent notification as required on modern Android.
 */
@AndroidEntryPoint
class BlockForegroundService : Service() {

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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
    }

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
