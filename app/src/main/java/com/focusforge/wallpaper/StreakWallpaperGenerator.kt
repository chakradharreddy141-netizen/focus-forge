package com.focusforge.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.*
import com.focusforge.data.db.StreakDao
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.WallpaperTemplate
import com.focusforge.domain.model.Streak
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

enum class WallpaperTarget {
    LOCK_SCREEN,
    HOME_SCREEN,
    BOTH
}

/**
 * Generates high-resolution lock/home screen wallpapers displaying active habit streaks
 * and motivational quotes using Android's native Canvas + WallpaperManager.
 */
@Singleton
class StreakWallpaperGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streakDao: StreakDao,
    private val preferences: FocusForgePreferences
) {
    private val quotes = listOf(
        "Discipline is choosing what you want most over what you want now.",
        "One day at a time. Protect your focus.",
        "Small daily wins compound into an unbreakable life.",
        "Do not trade your future for a cheap distraction.",
        "Stay present. Stay dangerous."
    )

    suspend fun generateBitmap(
        template: WallpaperTemplate,
        width: Int? = null,
        height: Int? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        val metrics = context.resources.displayMetrics
        val w = width ?: metrics.widthPixels.coerceAtLeast(1080)
        val h = height ?: metrics.heightPixels.coerceAtLeast(2400)

        val wallpaperStreaks = streakDao.getWallpaperStreaks().ifEmpty {
            streakDao.getAllStreaksOnce().take(3)
        }

        renderBitmap(w, h, template, wallpaperStreaks)
    }

    suspend fun applyWallpaper(
        template: WallpaperTemplate,
        target: WallpaperTarget = WallpaperTarget.LOCK_SCREEN
    ): Boolean = withContext(Dispatchers.IO) {
        val bitmap = generateBitmap(template)
        runCatching {
            val mgr = WallpaperManager.getInstance(context)
            val flag = when (target) {
                WallpaperTarget.LOCK_SCREEN -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.HOME_SCREEN -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
            }
            mgr.setBitmap(bitmap, null, true, flag)
            true
        }.getOrDefault(false)
    }

    suspend fun refreshIfAutoEnabled() {
        val settings = preferences.getSnapshot()
        if (settings.autoUpdateWallpaper) {
            val streaks = streakDao.getWallpaperStreaks()
            if (streaks.isNotEmpty()) {
                applyWallpaper(settings.wallpaperTemplate, WallpaperTarget.LOCK_SCREEN)
            }
        }
    }

    private fun renderBitmap(
        w: Int,
        h: Int,
        template: WallpaperTemplate,
        streaks: List<Streak>
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (template) {
            WallpaperTemplate.MINIMAL_AMOLED -> {
                bgPaint.color = Color.BLACK
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            }
            WallpaperTemplate.DARK_SLATE -> {
                bgPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(0xFF0F172A.toInt(), 0xFF1E293B.toInt(), 0xFF090D16.toInt()),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            }
            WallpaperTemplate.TEAL_FORGE -> {
                bgPaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0xFF071318.toInt(), 0xFF0F292E.toInt(), 0xFF050A0E.toInt()),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            }
            WallpaperTemplate.BOLD_TYPOGRAPHIC -> {
                bgPaint.color = 0xFF0B0B10.toInt()
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            }
        }

        val accentColor = when (template) {
            WallpaperTemplate.MINIMAL_AMOLED -> 0xFFE5E7EB.toInt()
            WallpaperTemplate.DARK_SLATE -> 0xFF38BDF8.toInt()
            WallpaperTemplate.TEAL_FORGE -> 0xFF64FFDA.toInt()
            WallpaperTemplate.BOLD_TYPOGRAPHIC -> 0xFFFF6B6B.toInt()
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = w * 0.036f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
        }

        // Leave generous top margin for lock screen clock (~36% height)
        var cursorY = h * 0.38f

        canvas.drawText("FOCUSFORGE STREAKS", w / 2f, cursorY, titlePaint)
        cursorY += h * 0.045f

        val heroStreak = streaks.firstOrNull()
        if (heroStreak == null) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = w * 0.055f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("STAY PRESENT", w / 2f, cursorY + 40f, emptyPaint)
        } else {
            val numberSize = if (template == WallpaperTemplate.BOLD_TYPOGRAPHIC) w * 0.23f else w * 0.18f
            val heroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = numberSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            cursorY += numberSize * 0.85f
            canvas.drawText("${heroStreak.currentCount}", w / 2f, cursorY, heroPaint)

            cursorY += h * 0.035f
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 255, 255)
                textSize = w * 0.048f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${heroStreak.emoji}  ${heroStreak.name.uppercase()}  ·  DAYS",
                w / 2f,
                cursorY,
                labelPaint
            )

            // 30-day progress dot matrix
            cursorY += h * 0.045f
            val dotRadius = w * 0.011f
            val dotSpacing = w * 0.038f
            val cols = 10
            val gridStartX = (w - (cols - 1) * dotSpacing) / 2f
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val filledDays = heroStreak.currentCount.coerceAtMost(30)

            for (i in 0 until 30) {
                val row = i / cols
                val col = i % cols
                val cx = gridStartX + col * dotSpacing
                val cy = cursorY + row * dotSpacing
                dotPaint.color = if (i < filledDays) accentColor else Color.argb(45, 255, 255, 255)
                canvas.drawCircle(cx, cy, dotRadius, dotPaint)
            }
            cursorY += 3 * dotSpacing + h * 0.03f

            // Secondary streaks
            val secondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 255, 255, 255)
                textSize = w * 0.036f
                textAlign = Paint.Align.CENTER
            }
            streaks.drop(1).take(2).forEach { st ->
                canvas.drawText(
                    "${st.emoji}  ${st.name}: ${st.currentCount} days (best ${st.bestCount})",
                    w / 2f,
                    cursorY,
                    secondaryPaint
                )
                cursorY += h * 0.035f
            }
        }

        // Bottom quote & date stamp
        val quote = quotes[(LocalDate.now().dayOfYear) % quotes.size]
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 255, 255, 255)
            textSize = w * 0.032f
            textAlign = Paint.Align.CENTER
        }
        val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        canvas.drawText(quote, w / 2f, h * 0.84f, quotePaint)

        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 180
            textSize = w * 0.03f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Updated $dateLabel", w / 2f, h * 0.875f, datePaint)

        return bitmap
    }
}
