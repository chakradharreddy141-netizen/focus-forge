package com.focusforge.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focusforge.MainActivity
import com.focusforge.R

/**
 * Minimalist Split-Flap Flip Clock home screen widget inspired by Simple Flip Clock.
 * Uses native TextClock views for zero-battery live minute updates.
 */
class FlipClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val openIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_flip_clock)
            views.setOnClickPendingIntent(R.id.flip_widget_root, openIntent)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
