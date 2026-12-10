package com.focusforge.ui.focus

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.ColorDrawable
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.cos
import kotlin.math.sin
import com.focusforge.data.prefs.FlipClockDisplayStyle
import com.focusforge.data.prefs.FlipClockFont
import com.focusforge.data.prefs.FlipClockTheme
import com.focusforge.domain.timer.AmbientSound
import com.focusforge.service.FocusTimerService.TimerState
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class WorldClockCity(
    val zoneId: String,
    val cityName: String
)

data class WorldClockRowInfo(
    val zoneId: String,
    val cityName: String,
    val timeText: String,
    val subtitleText: String,
    val isNight: Boolean,
    val dayNightLabel: String
)

object WorldClockCatalog {
    val ALL_CITIES: List<WorldClockCity> = listOf(
        WorldClockCity("America/New_York", "New York"),
        WorldClockCity("America/Chicago", "Chicago"),
        WorldClockCity("America/Los_Angeles", "San Francisco"),
        WorldClockCity("America/Toronto", "Toronto"),
        WorldClockCity("America/Sao_Paulo", "Sao Paulo"),
        WorldClockCity("Europe/London", "London"),
        WorldClockCity("Europe/Paris", "Paris"),
        WorldClockCity("Europe/Berlin", "Berlin"),
        WorldClockCity("Europe/Zurich", "Zurich"),
        WorldClockCity("Europe/Moscow", "Moscow"),
        WorldClockCity("Asia/Dubai", "Dubai"),
        WorldClockCity("Asia/Kolkata", "New Delhi (IST)"),
        WorldClockCity("Asia/Singapore", "Singapore"),
        WorldClockCity("Asia/Shanghai", "Shanghai"),
        WorldClockCity("Asia/Hong_Kong", "Hong Kong"),
        WorldClockCity("Asia/Tokyo", "Tokyo"),
        WorldClockCity("Asia/Seoul", "Seoul"),
        WorldClockCity("Australia/Sydney", "Sydney"),
        WorldClockCity("Pacific/Auckland", "Auckland"),
        WorldClockCity("America/Anchorage", "Alaska")
    )

    fun displayNameFor(zoneId: String): String =
        ALL_CITIES.firstOrNull { it.zoneId == zoneId }?.cityName
            ?: zoneId.substringAfterLast('/').replace('_', ' ')

    fun formatCitySnapshot(zoneId: String, nowLocal: ZonedDateTime, use24h: Boolean): Triple<String, String, String> {
        val row = formatCityRow(zoneId, nowLocal, use24h)
        return Triple(row.cityName, row.timeText, row.subtitleText)
    }

    fun formatCityRow(zoneId: String, nowLocal: ZonedDateTime, use24h: Boolean): WorldClockRowInfo {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(nowLocal.zone)
        val zoned = nowLocal.withZoneSameInstant(zone)
        val timeFmt = DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "hh:mm a")
        val dateDayFmt = DateTimeFormatter.ofPattern("MMM d EEEE")
        val diffSeconds = zoned.offset.totalSeconds - nowLocal.offset.totalSeconds
        val absSeconds = kotlin.math.abs(diffSeconds)
        val diffHrs = absSeconds / 3600
        val diffMins = (absSeconds % 3600) / 60
        val sign = if (diffSeconds >= 0) "+" else "-"
        val offsetStr = if (diffSeconds == 0) {
            "Local"
        } else {
            "$sign%02d:%02d".format(diffHrs, diffMins)
        }
        val dayDelta = ChronoUnit.DAYS.between(nowLocal.toLocalDate(), zoned.toLocalDate())
        val prefix = when (dayDelta) {
            1L -> "Tomorrow, "
            -1L -> "Yesterday, "
            else -> ""
        }
        val isNight = zoned.hour < 6 || zoned.hour >= 19
        return WorldClockRowInfo(
            zoneId = zoneId,
            cityName = displayNameFor(zoneId),
            timeText = zoned.format(timeFmt),
            subtitleText = "${zoned.format(dateDayFmt)}, $prefix$offsetStr",
            isNight = isNight,
            dayNightLabel = if (isNight) "Night" else "Day"
        )
    }
}

/**
 * Full-screen Desk Flip Clock faithful to com.wssc.simpleclock:
 * - Portrait: 2 stacked giant split cards (Hour with yyyy/MM/dd + AM/PM, Minute with Weekday + corner Seconds)
 * - Landscape: 2 side-by-side giant split cards (or 3 cards for HH:MM:SS timer/stopwatch)
 * - Illustrated canvas scenes or pure matte dark/paper surface
 * - Clean minimal corner battery & day/night indicator
 * - Tap anywhere toggles sleek circular bottom-right HUD buttons (matching shot_4)
 */
@Composable
internal fun FullscreenFlipClockOverlay(
    mode: FlipStageMode,
    timerState: TimerState,
    palette: FlipClockPalette,
    theme: FlipClockTheme,
    font: FlipClockFont,
    displayStyle: FlipClockDisplayStyle,
    use24h: Boolean,
    showSeconds: Boolean,
    showDate: Boolean,
    keepScreenOn: Boolean,
    flipTickSound: Boolean,
    landscapeScale: Float,
    brightness: Float,
    burnInProtection: Boolean,
    hideNotificationsFullscreen: Boolean,
    activeSound: AmbientSound,
    now: ZonedDateTime,
    timerFirst: String,
    timerSecond: String,
    timerThird: String?,
    onFlipTick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleDisplayStyle: () -> Unit,
    onToggleTickSound: () -> Unit,
    onChangeLandscapeScale: (Float) -> Unit,
    onChangeBrightness: (Float) -> Unit,
    onCycleTheme: () -> Unit,
    onOpenCustomizer: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        val context = LocalContext.current
        var showHud by remember { mutableStateOf(false) }

        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            ?: (context as? ComponentActivity)?.window

        LaunchedEffect(showHud) {
            dialogWindow?.let { win ->
                WindowCompat.getInsetsController(win, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            if (showHud) {
                delay(5000L)
                showHud = false
            }
        }

        DisposableEffect(view, keepScreenOn, brightness, hideNotificationsFullscreen) {
            val prevKeepOn = view.keepScreenOn
            view.keepScreenOn = keepScreenOn

            var prevBrightness = -1f
            dialogWindow?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.setBackgroundDrawable(ColorDrawable(palette.background.toArgb()))
                win.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                val attrs = win.attributes
                prevBrightness = attrs.screenBrightness
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (brightness >= 0f) {
                    attrs.screenBrightness = brightness.coerceIn(0.05f, 1.0f)
                }
                win.attributes = attrs
                WindowCompat.getInsetsController(win, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }

            // Silence incoming notification pop-ups via DND during Fullscreen Desk mode if access granted
            val notifMgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            var previousInterruptionFilter: Int? = null
            if (hideNotificationsFullscreen && notifMgr.isNotificationPolicyAccessGranted) {
                previousInterruptionFilter = notifMgr.currentInterruptionFilter
                if (previousInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALARMS) {
                    runCatching { notifMgr.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS) }
                }
            }

            onDispose {
                view.keepScreenOn = prevKeepOn
                dialogWindow?.let { win ->
                    win.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                    val attrs = win.attributes
                    attrs.screenBrightness = prevBrightness
                    win.attributes = attrs
                    WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
                }
                previousInterruptionFilter?.let { prev ->
                    if (notifMgr.isNotificationPolicyAccessGranted) {
                        runCatching { notifMgr.setInterruptionFilter(prev) }
                    }
                }
            }
        }

        val batteryInfo = remember(now.minute) { readOfflineBatteryInfo(context) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showHud = !showHud },
            contentAlignment = Alignment.Center
        ) {
            FlipClockBackdropCanvas(
                theme = theme,
                palette = palette,
                modifier = Modifier.matchParentSize()
            )

            val stageWidth = maxWidth
            val stageHeight = maxHeight
            val isLandscape = stageWidth > stageHeight
            val fontFamily = font.toFontFamily()
            val dateStr = if (showDate) now.format(DateTimeFormatter.ofPattern("yyyy/MM/dd")) else null
            val weekdayStr = if (showDate) now.format(DateTimeFormatter.ofPattern("EEEE")) else null

            val shiftX = if (burnInProtection) (cos(now.minute * 0.35) * 6.0).toFloat() else 0f
            val shiftY = if (burnInProtection) (sin(now.minute * 0.25) * 6.0).toFloat() else 0f

            Box(
                modifier = Modifier.offset(x = shiftX.dp, y = shiftY.dp),
                contentAlignment = Alignment.Center
            ) {
                if (displayStyle == FlipClockDisplayStyle.ANALOG && mode == FlipStageMode.CLOCK) {
                    val baseDial = minOf(stageWidth, stageHeight) * if (isLandscape) 0.78f * landscapeScale.coerceIn(0.55f, 1.0f) else 0.72f
                    val dialSize = baseDial.coerceIn(180.dp, 380.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SimpleAnalogClockDial(
                            now = now,
                            palette = palette,
                            showSeconds = showSeconds,
                            dialSize = dialSize
                        )
                        if (showDate) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "$dateStr  $weekdayStr",
                                color = palette.subtleText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    val firstText: String
                    val secondText: String
                    val thirdText: String?
                    val amPm: String?
                    val topHeader: String?
                    val bottomHeader: String?
                    val cornerSec: String?

                    if (mode == FlipStageMode.CLOCK) {
                        val hr24 = now.hour
                        val hr12 = if (hr24 % 12 == 0) 12 else hr24 % 12
                        firstText = "%02d".format(if (use24h) hr24 else hr12)
                        secondText = "%02d".format(now.minute)
                        thirdText = null
                        amPm = if (use24h) null else if (hr24 < 12) "AM" else "PM"
                        topHeader = dateStr
                        bottomHeader = weekdayStr
                        cornerSec = if (showSeconds) "%02d".format(now.second) else null
                    } else {
                        firstText = timerFirst
                        secondText = timerSecond
                        thirdText = timerThird
                        amPm = null
                        topHeader = if (showDate) mode.label else null
                        bottomHeader = if (showDate) weekdayStr else null
                        cornerSec = null
                    }

                    if (isLandscape) {
                        val count = if (thirdText != null) 3 else 2
                        val maxSide = minOf((stageWidth - 48.dp) / count, stageHeight * 0.90f)
                        val side = (maxSide * landscapeScale.coerceIn(0.55f, 1.0f)).coerceIn(96.dp, 350.dp)
                        val digitSp = (side.value * 0.54f).sp
                        val tileGap = (18.dp * landscapeScale.coerceIn(0.6f, 1.0f)).coerceIn(10.dp, 22.dp)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(tileGap),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SplitFlapTile(
                                valueText = firstText,
                                palette = palette,
                                fontFamily = fontFamily,
                                tileWidth = side,
                                tileHeight = side,
                                fontSize = digitSp,
                                headerText = topHeader,
                                amPmBadge = amPm,
                                onFlipTick = onFlipTick
                            )
                            SplitFlapTile(
                                valueText = secondText,
                                palette = palette,
                                fontFamily = fontFamily,
                                tileWidth = side,
                                tileHeight = side,
                                fontSize = digitSp,
                                headerText = bottomHeader,
                                cornerSecondsText = if (thirdText == null) cornerSec else null,
                                onFlipTick = onFlipTick
                            )
                            if (thirdText != null) {
                                SplitFlapTile(
                                    valueText = thirdText,
                                    palette = palette,
                                    fontFamily = fontFamily,
                                    tileWidth = side,
                                    tileHeight = side,
                                    fontSize = digitSp,
                                    onFlipTick = onFlipTick
                                )
                            }
                        }
                    } else {
                        if (thirdText != null) {
                            val side = ((stageWidth - 48.dp) / 3f).coerceIn(88.dp, 128.dp)
                            val digitSp = (side.value * 0.52f).sp
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SplitFlapTile(firstText, palette, fontFamily, side, side * 1.1f, digitSp, headerText = topHeader, onFlipTick = onFlipTick)
                                SplitFlapTile(secondText, palette, fontFamily, side, side * 1.1f, digitSp, headerText = bottomHeader, onFlipTick = onFlipTick)
                                SplitFlapTile(thirdText, palette, fontFamily, side, side * 1.1f, digitSp, onFlipTick = onFlipTick)
                            }
                        } else {
                            val cardW = (stageWidth * 0.80f).coerceIn(220.dp, 340.dp)
                            val cardH = minOf(cardW * 0.92f, (stageHeight - 108.dp) / 2f).coerceIn(190.dp, 310.dp)
                            val digitSp = (minOf(cardW, cardH).value * 0.56f).sp
                            Column(
                                verticalArrangement = Arrangement.spacedBy(26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                SplitFlapTile(
                                    valueText = firstText,
                                    palette = palette,
                                    fontFamily = fontFamily,
                                    tileWidth = cardW,
                                    tileHeight = cardH,
                                    fontSize = digitSp,
                                    headerText = topHeader,
                                    amPmBadge = amPm,
                                    onFlipTick = onFlipTick
                                )
                                SplitFlapTile(
                                    valueText = secondText,
                                    palette = palette,
                                    fontFamily = fontFamily,
                                    tileWidth = cardW,
                                    tileHeight = cardH,
                                    fontSize = digitSp,
                                    headerText = bottomHeader,
                                    cornerSecondsText = cornerSec,
                                    onFlipTick = onFlipTick
                                )
                            }
                        }
                    }
                }
            }

            // Top-right subtle desk telemetry (Day/Night icon + Sound + Battery) - hidden when HUD takes priority on narrow view
            val isNight = now.hour < 6 || now.hour >= 19
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isNight) Icons.Default.Nightlight else Icons.Default.WbSunny,
                    contentDescription = null,
                    tint = Color(0xFFFACC15),
                    modifier = Modifier.size(16.dp)
                )
                if (activeSound != AmbientSound.NONE) {
                    Text(
                        text = activeSound.label,
                        color = palette.subtleText.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                batteryInfo?.let { (pct, charging) ->
                    BatteryPillIndicator(pct = pct, isCharging = charging, textColor = palette.subtleText)
                }
            }

            // Sleek HUD on tap: top-left Theme & DND pills + bottom-right Size / Brightness / Controls
            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(20.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onCycleTheme,
                        color = palette.chipContainer.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = theme.label,
                            color = palette.digitColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        onClick = {
                            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            if (!nm.isNotificationPolicyAccessGranted) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        },
                        color = palette.chipContainer.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        val dndReady = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                            .isNotificationPolicyAccessGranted
                        Text(
                            text = if (hideNotificationsFullscreen && dndReady) "Alerts Silenced" else "Allow DND",
                            color = if (hideNotificationsFullscreen && dndReady) palette.accent else palette.subtleText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showHud,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLandscape) {
                        Surface(
                            color = palette.chipContainer.copy(alpha = 0.9f),
                            shape = CircleShape
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { onChangeLandscapeScale((landscapeScale - 0.08f).coerceIn(0.55f, 1.0f)) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Smaller clock", tint = palette.digitColor, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = "${(landscapeScale * 100).toInt()}%",
                                    color = palette.digitColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { onChangeLandscapeScale((landscapeScale + 0.08f).coerceIn(0.55f, 1.0f)) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Larger clock", tint = palette.digitColor, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    // Brightness cycle pill (System -> Dim 15% -> Soft 45% -> Bright 95%)
                    DeskCircleButton(
                        icon = if (brightness in 0f..0.3f) Icons.Default.BrightnessLow else Icons.Default.BrightnessMedium,
                        contentDescription = "Cycle desk brightness",
                        palette = palette,
                        onClick = {
                            val nextB = when {
                                brightness < 0f -> 0.15f
                                brightness < 0.30f -> 0.45f
                                brightness < 0.70f -> 0.95f
                                else -> -1f
                            }
                            onChangeBrightness(nextB)
                        }
                    )

                    if (mode != FlipStageMode.CLOCK) {
                        DeskCircleButton(
                            icon = if (timerState == TimerState.RUNNING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or pause",
                            palette = palette,
                            onClick = onTogglePlayPause
                        )
                        if (timerState == TimerState.RUNNING || timerState == TimerState.PAUSED) {
                            DeskCircleButton(
                                icon = Icons.Default.Stop,
                                contentDescription = "Reset timer",
                                palette = palette,
                                onClick = onResetTimer
                            )
                        }
                    } else {
                        DeskCircleButton(
                            icon = if (displayStyle == FlipClockDisplayStyle.DIGITAL) Icons.Default.AccessTime else Icons.Default.ViewModule,
                            contentDescription = "Switch analog or digital",
                            palette = palette,
                            onClick = onToggleDisplayStyle
                        )
                    }
                    DeskCircleButton(
                        icon = if (flipTickSound) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        contentDescription = "Flip tick sound",
                        palette = palette,
                        onClick = onToggleTickSound
                    )
                    DeskCircleButton(
                        icon = Icons.Default.Palette,
                        contentDescription = "Customize style",
                        palette = palette,
                        onClick = onOpenCustomizer
                    )
                    DeskCircleButton(
                        icon = Icons.Default.FullscreenExit,
                        contentDescription = "Exit fullscreen",
                        palette = palette,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun DeskCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    palette: FlipClockPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(palette.chipContainer.copy(alpha = 0.88f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.digitColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun BatteryPillIndicator(
    pct: Int,
    isCharging: Boolean,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 13.dp)) {
                drawRoundRect(
                    color = textColor.copy(alpha = 0.7f),
                    size = Size(size.width - 3.dp.toPx(), size.height),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawRect(
                    color = textColor.copy(alpha = 0.7f),
                    topLeft = Offset(size.width - 2.dp.toPx(), size.height * 0.3f),
                    size = Size(2.dp.toPx(), size.height * 0.4f)
                )
            }
            Text(
                text = "$pct",
                color = textColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (isCharging) {
            Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = null,
                tint = Color(0xFFFACC15),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

private fun readOfflineBatteryInfo(context: Context): Pair<Int, Boolean>? = runCatching {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    pct to charging
}.getOrNull()

/**
 * Full-screen World Clock view matching com.wssc.simpleclock (shot_5):
 * Pure dark surface, large local hero clock + date header, clean edit/add icons,
 * and spacious rounded city cards with real offline Day/Night state & offset.
 */
@Composable
internal fun WorldClockFullModal(
    selectedZones: List<String>,
    now: ZonedDateTime,
    use24h: Boolean,
    palette: FlipClockPalette,
    onToggleZone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        var editMode by remember { mutableStateOf(false) }
        var showAddPicker by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }

        val localTimeText = remember(now.minute, use24h) {
            now.format(DateTimeFormatter.ofPattern(if (use24h) "HH : mm" else "hh : mm a"))
        }
        val localDateText = remember(now.toLocalDate()) {
            now.format(DateTimeFormatter.ofPattern("MMMM d, yyyy EEEE"))
        }

        val bgColor = if (palette.isLightSurface) palette.background else Color.Black
        val cardColor = if (palette.isLightSurface) palette.cardTop else Color(0xFF1A1A1C)
        val primaryText = if (palette.isLightSurface) Color(0xFF18181B) else Color(0xFFE5E5E7)
        val secondaryText = if (palette.isLightSurface) Color(0xFF6B7280) else Color(0xFF9CA3AF)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Top bar matching shot_5
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardColor)
                        .clickable { onDismiss() }
                        .align(Alignment.CenterStart),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = primaryText
                    )
                }
                Text(
                    text = "World clock",
                    color = primaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Large Hero Time + Date subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = localTimeText,
                    color = primaryText,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = localDateText,
                    color = secondaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Edit + Add icons right-aligned (exact shot_5 placement)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { editMode = !editMode }) {
                    Icon(
                        imageVector = if (editMode) Icons.Default.Check else Icons.Default.EditNote,
                        contentDescription = "Edit cities",
                        tint = if (editMode) palette.accent else primaryText
                    )
                }
                IconButton(onClick = { showAddPicker = true }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add city",
                        tint = primaryText
                    )
                }
            }

            if (selectedZones.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Tap + above to add world cities",
                        color = secondaryText,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(selectedZones, key = { it }) { zoneId ->
                        val info = WorldClockCatalog.formatCityRow(zoneId, now, use24h)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(cardColor)
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.cityName,
                                    color = primaryText,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = info.subtitleText,
                                    color = secondaryText,
                                    fontSize = 13.sp
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = info.timeText,
                                    color = primaryText,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = if (info.isNight) Icons.Default.Nightlight else Icons.Default.WbSunny,
                                        contentDescription = null,
                                        tint = if (info.isNight) Color(0xFFFACC15) else Color(0xFF60A5FA),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = info.dayNightLabel,
                                        color = secondaryText,
                                        fontSize = 10.sp
                                    )
                                }
                                if (editMode) {
                                    IconButton(onClick = { onToggleZone(zoneId) }) {
                                        Icon(
                                            imageVector = Icons.Default.RemoveCircle,
                                            contentDescription = "Remove city",
                                            tint = Color(0xFFFF6B6B)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAddPicker) {
            val filtered = WorldClockCatalog.ALL_CITIES.filter {
                searchQuery.isBlank() ||
                    it.cityName.contains(searchQuery, ignoreCase = true) ||
                    it.zoneId.contains(searchQuery, ignoreCase = true)
            }
            AlertDialog(
                onDismissRequest = { showAddPicker = false },
                title = { Text("Add City Clock") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search city or timezone") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(filtered, key = { it.zoneId }) { city ->
                                val selected = city.zoneId in selectedZones
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onToggleZone(city.zoneId) }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = selected, onCheckedChange = { onToggleZone(city.zoneId) })
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(city.cityName, fontWeight = FontWeight.Medium)
                                        Text(city.zoneId, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { showAddPicker = false }) { Text("Done") }
                }
            )
        }
    }
}

@Composable
internal fun FlipClockCustomizerDialog(
    currentTheme: FlipClockTheme,
    currentFont: FlipClockFont,
    currentDisplayStyle: FlipClockDisplayStyle,
    use24h: Boolean,
    showSeconds: Boolean,
    showDate: Boolean,
    keepScreenOn: Boolean,
    flipTickSound: Boolean,
    landscapeScale: Float,
    brightness: Float,
    burnInProtection: Boolean,
    hideNotificationsFullscreen: Boolean,
    onSelectTheme: (FlipClockTheme) -> Unit,
    onSelectFont: (FlipClockFont) -> Unit,
    onSelectDisplayStyle: (FlipClockDisplayStyle) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onToggleSeconds: (Boolean) -> Unit,
    onToggleDate: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleFlipTickSound: (Boolean) -> Unit,
    onChangeLandscapeScale: (Float) -> Unit,
    onChangeBrightness: (Float) -> Unit,
    onToggleBurnInProtection: (Boolean) -> Unit,
    onToggleHideNotifications: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val notifMgr = remember { context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    val dndGranted = notifMgr.isNotificationPolicyAccessGranted

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Flip Clock Style & Desk Display") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Clock Face", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlipClockDisplayStyle.entries.forEach { style ->
                            FilterChip(
                                selected = currentDisplayStyle == style,
                                onClick = { onSelectDisplayStyle(style) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }

                item {
                    Text("Theme & Scenic Backdrop", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FlipClockTheme.entries) { theme ->
                            val swatch = FlipClockPalette.from(theme)
                            val selected = currentTheme == theme
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectTheme(theme) }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(swatch.background)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 34.dp, height = 22.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(swatch.cardTop),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "15",
                                            color = swatch.digitColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = theme.label,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                item {
                    Text("Landscape Clock Size (${(landscapeScale * 100).toInt()}%)", fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = landscapeScale,
                        onValueChange = onChangeLandscapeScale,
                        valueRange = 0.55f..1.0f
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Compact" to 0.65f, "Balanced" to 0.85f, "Large" to 0.94f, "Max" to 1.0f).forEach { (lbl, valF) ->
                            item {
                                FilterChip(
                                    selected = kotlin.math.abs(landscapeScale - valF) < 0.03f,
                                    onClick = { onChangeLandscapeScale(valF) },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }
                }

                item {
                    Text("Fullscreen Brightness", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("System" to -1f, "Night 15%" to 0.15f, "Soft 45%" to 0.45f, "Bright" to 0.95f).forEach { (lbl, valB) ->
                            item {
                                FilterChip(
                                    selected = if (valB < 0f) brightness < 0f else kotlin.math.abs(brightness - valB) < 0.08f,
                                    onClick = { onChangeBrightness(valB) },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }
                }

                item {
                    Text("Digit Font", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FlipClockFont.entries) { font ->
                            FilterChip(
                                selected = currentFont == font,
                                onClick = { onSelectFont(font) },
                                label = { Text(font.label) }
                            )
                        }
                    }
                }

                item {
                    SettingSwitchRow("24-Hour Clock", use24h, onToggle24h)
                    SettingSwitchRow("Show Corner Seconds", showSeconds, onToggleSeconds)
                    SettingSwitchRow("Show Date & Weekday", showDate, onToggleDate)
                    SettingSwitchRow("Mechanical Flip Click Sound", flipTickSound, onToggleFlipTickSound)
                    SettingSwitchRow("OLED Burn-In Shift", burnInProtection, onToggleBurnInProtection)
                    SettingSwitchRow("Hide Notifications in Fullscreen", hideNotificationsFullscreen) { checked ->
                        onToggleHideNotifications(checked)
                        if (checked && !dndGranted) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    }
                    SettingSwitchRow("Keep Screen Awake", keepScreenOn, onToggleKeepScreenOn)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun SettingSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
