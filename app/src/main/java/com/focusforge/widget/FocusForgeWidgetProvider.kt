package com.focusforge.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focusforge.MainActivity
import com.focusforge.R
import com.focusforge.data.db.FocusForgeDatabase
import com.focusforge.service.BlockAccessibilityService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Home screen dashboard widget showing today's screen time, blocked count,
 * top active streak, and protection status.
 */
class FocusForgeWidgetProvider : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun database(): FocusForgeDatabase
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WidgetEntryPoint::class.java
                )
                val db = entryPoint.database()
                val today = LocalDate.now()
                val totalMin = db.usageLogDao().getTotalMinutesForDate(today) ?: 0
                val totalBlocked = db.usageLogDao().getTotalBlockedForDate(today) ?: 0
                val streaks = db.streakDao().getAllStreaksOnce()
                val topStreak = streaks.maxByOrNull { it.currentCount }

                val openIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )

                for (widgetId in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_focusforge).apply {
                        setOnClickPendingIntent(R.id.widget_root, openIntent)
                        setTextViewText(
                            R.id.widget_status,
                            if (BlockAccessibilityService.isRunning) "ACTIVE" else "OFF"
                        )
                        setTextViewText(
                            R.id.widget_screen_time,
                            if (totalMin < 60) "${totalMin}m" else "${totalMin / 60}h ${totalMin % 60}m"
                        )
                        setTextViewText(R.id.widget_blocked_count, "$totalBlocked")
                        setTextViewText(
                            R.id.widget_streak,
                            "${topStreak?.currentCount ?: 0}d"
                        )
                        setTextViewText(
                            R.id.widget_streak_label,
                            topStreak?.name ?: "No Streak"
                        )
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            }
            pendingResult.finish()
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FocusForgeWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, FocusForgeWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
