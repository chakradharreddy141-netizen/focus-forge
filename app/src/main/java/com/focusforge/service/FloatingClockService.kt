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
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.focusforge.MainActivity
import com.focusforge.domain.model.FocusType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalTime
import kotlin.math.abs

/**
 * Draggable miniature split-flap Floating Clock overlay modeled after Simple Flip Clock.
 * Displays two mini split cards (Hours | Minutes or Focus MM | SS) with matte dark cards.
 */
class FloatingClockService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingView: LinearLayout? = null
    private var labelView: TextView? = null
    private var leftCardText: TextView? = null
    private var rightCardText: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var use24h = false
    private var bgColor = Color.parseColor("#F0000000")
    private var cardColor = Color.parseColor("#FF1D1D1F")
    private var digitColor = Color.parseColor("#FFC8C8CA")
    private var subtleColor = Color.parseColor("#FFB4B4B8")

    companion object {
        const val ACTION_START = "com.focusforge.FLOATING_CLOCK_START"
        const val ACTION_STOP = "com.focusforge.FLOATING_CLOCK_STOP"
        const val EXTRA_USE_24H = "use_24h"
        const val EXTRA_BG_COLOR = "bg_color"
        const val EXTRA_CARD_COLOR = "card_color"
        const val EXTRA_DIGIT_COLOR = "digit_color"
        const val EXTRA_SUBTLE_COLOR = "subtle_color"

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
        intent?.let {
            if (it.hasExtra(EXTRA_BG_COLOR)) bgColor = it.getIntExtra(EXTRA_BG_COLOR, bgColor)
            if (it.hasExtra(EXTRA_CARD_COLOR)) cardColor = it.getIntExtra(EXTRA_CARD_COLOR, cardColor)
            if (it.hasExtra(EXTRA_DIGIT_COLOR)) digitColor = it.getIntExtra(EXTRA_DIGIT_COLOR, digitColor)
            if (it.hasExtra(EXTRA_SUBTLE_COLOR)) subtleColor = it.getIntExtra(EXTRA_SUBTLE_COLOR, subtleColor)
        }
        if (floatingView == null) {
            attachFloatingWindow()
        }
        updateClockText()
        return START_NOT_STICKY
    }

    private fun buildMiniFlipCard(dp: Float): Pair<FrameLayout, TextView> {
        val cardW = (46 * dp).toInt()
        val cardH = (50 * dp).toInt()
        val container = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(cardW, cardH)
            background = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = 10 * dp
            }
        }
        val tv = TextView(this).apply {
            textSize = 24f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setTextColor(digitColor)
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val hinge = View(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (1.5f * dp).toInt().coerceAtLeast(2),
                Gravity.CENTER_VERTICAL
            )
        }
        container.addView(tv)
        container.addView(hinge)
        return container to tv
    }

    private fun attachFloatingWindow() {
        val dp = resources.displayMetrics.density
        val padH = (10 * dp).toInt()
        val padV = (8 * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 16 * dp
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (4 * dp).toInt())
        }

        val tagText = TextView(this).apply {
            text = "CLOCK"
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(subtleColor)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(subtleColor)
            setPadding((10 * dp).toInt(), 0, 0, 0)
            setOnClickListener { stopSelf() }
        }

        topRow.addView(tagText)
        topRow.addView(closeBtn)

        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val (leftCard, leftTv) = buildMiniFlipCard(dp)
        val (rightCard, rightTv) = buildMiniFlipCard(dp)
        (rightCard.layoutParams as LinearLayout.LayoutParams).marginStart = (6 * dp).toInt()
        cardsRow.addView(leftCard)
        cardsRow.addView(rightCard)

        root.addView(topRow)
        root.addView(cardsRow)

        labelView = tagText
        leftCardText = leftTv
        rightCardText = rightTv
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
            val totalSec = (ms / 1000L).coerceAtLeast(0L)
            val m = totalSec / 60L
            val s = totalSec % 60L
            labelView?.text = if (isSw) "STOPWATCH" else (FocusTimerService.activePlanTitle.value ?: "FOCUS")
            leftCardText?.text = "%02d".format(m.coerceAtMost(99L))
            rightCardText?.text = "%02d".format(s)
        } else {
            val now = LocalTime.now()
            val hr = if (use24h) now.hour else (if (now.hour % 12 == 0) 12 else now.hour % 12)
            labelView?.text = if (use24h) "CLOCK" else if (now.hour < 12) "AM" else "PM"
            leftCardText?.text = "%02d".format(hr)
            rightCardText?.text = "%02d".format(now.minute)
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
