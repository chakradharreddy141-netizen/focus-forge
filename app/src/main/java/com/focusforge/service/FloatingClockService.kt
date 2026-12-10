package com.focusforge.service

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.focusforge.MainActivity
import com.focusforge.domain.model.FocusType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Minimalist draggable Floating Flip Clock overlay inspired by Simple Flip Clock.
 * Displays either the active Focus/Pomodoro/Stopwatch countdown or the live clock.
 */
class FloatingClockService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingView: LinearLayout? = null
    private var labelView: TextView? = null
    private var timeView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var use24h = false

    companion object {
        const val ACTION_START = "com.focusforge.FLOATING_CLOCK_START"
        const val ACTION_STOP = "com.focusforge.FLOATING_CLOCK_STOP"
        const val EXTRA_USE_24H = "use_24h"

        private val _isShowing = MutableStateFlow(false)
        val isShowing: StateFlow<Boolean> = _isShowing
    }

    private val ticker = object : Runnable {
        override fun run() {
            updateClockText()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        use24h = intent?.getBooleanExtra(EXTRA_USE_24H, false) ?: false
        if (floatingView == null) {
            attachFloatingWindow()
        }
        updateClockText()
        return START_NOT_STICKY
    }

    private fun attachFloatingWindow() {
        val dp = resources.displayMetrics.density
        val padH = (14 * dp).toInt()
        val padV = (10 * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6141418"))
                cornerRadius = 14 * dp
                setStroke((1 * dp).toInt(), Color.parseColor("#FF2E2E35"))
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tagText = TextView(this).apply {
            text = "FLIP"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FF64FFDA"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FFA1A1AA"))
            setPadding((10 * dp).toInt(), 0, 0, 0)
            setOnClickListener { stopSelf() }
        }

        topRow.addView(tagText)
        topRow.addView(closeBtn)

        val clockText = TextView(this).apply {
            textSize = 24f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#FFF4F4F5"))
            setPadding(0, (2 * dp).toInt(), 0, 0)
        }

        root.addView(topRow)
        root.addView(clockText)

        labelView = tagText
        timeView = clockText
        floatingView = root

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (16 * dp).toInt()
            y = (120 * dp).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        root.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initialX - dx
                    params.y = initialY + dy
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(root, params)
            _isShowing.value = true
            handler.post(ticker)
        }
    }

    private fun updateClockText() {
        val state = FocusTimerService.timerState.value
        val activeFocus = state == FocusTimerService.TimerState.RUNNING || state == FocusTimerService.TimerState.PAUSED
        if (activeFocus) {
            val isSw = FocusTimerService.activeFocusType.value == FocusType.STOPWATCH
            val ms = if (isSw) FocusTimerService.elapsedMs.value else FocusTimerService.remainingMs.value
            val totalSec = ms / 1000L
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            labelView?.text = if (isSw) "STOPWATCH" else (FocusTimerService.activePlanTitle.value ?: "FOCUS")
            timeView?.text = if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        } else {
            val now = LocalTime.now()
            val fmt = DateTimeFormatter.ofPattern(if (use24h) "HH:mm:ss" else "hh:mm:ss a")
            labelView?.text = "CLOCK"
            timeView?.text = now.format(fmt)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(ticker)
        floatingView?.let { runCatching { windowManager.removeView(it) } }
        floatingView = null
        _isShowing.value = false
    }
}
