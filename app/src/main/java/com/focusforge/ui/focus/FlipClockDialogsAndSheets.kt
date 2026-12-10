package com.focusforge.ui.focus

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.focusforge.data.prefs.FlipClockFont
import com.focusforge.data.prefs.FlipClockTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class WorldClockCity(
    val zoneId: String,
    val cityName: String
)

object WorldClockCatalog {
    val ALL_CITIES: List<WorldClockCity> = listOf(
        WorldClockCity("America/New_York", "New York"),
        WorldClockCity("America/Los_Angeles", "San Francisco"),
        WorldClockCity("Europe/London", "London"),
        WorldClockCity("Europe/Paris", "Paris"),
        WorldClockCity("Europe/Berlin", "Berlin"),
        WorldClockCity("Asia/Dubai", "Dubai"),
        WorldClockCity("Asia/Kolkata", "India (IST)"),
        WorldClockCity("Asia/Singapore", "Singapore"),
        WorldClockCity("Asia/Tokyo", "Tokyo"),
        WorldClockCity("Asia/Seoul", "Seoul"),
        WorldClockCity("Australia/Sydney", "Sydney"),
        WorldClockCity("America/Sao_Paulo", "Sao Paulo")
    )

    fun displayNameFor(zoneId: String): String =
        ALL_CITIES.firstOrNull { it.zoneId == zoneId }?.cityName
            ?: zoneId.substringAfterLast('/').replace('_', ' ')

    fun formatCitySnapshot(zoneId: String, nowLocal: ZonedDateTime, use24h: Boolean): Triple<String, String, String> {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(nowLocal.zone)
        val zoned = nowLocal.withZoneSameInstant(zone)
        val timeFmt = DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "hh:mm a")
        val dayDelta = ChronoUnit.DAYS.between(nowLocal.toLocalDate(), zoned.toLocalDate())
        val diffHours = (zoned.offset.totalSeconds - nowLocal.offset.totalSeconds) / 3600.0
        val offsetStr = when {
            diffHours == 0.0 -> "Local"
            diffHours % 1.0 == 0.0 -> if (diffHours > 0) "+${diffHours.toInt()}h" else "${diffHours.toInt()}h"
            else -> if (diffHours > 0) "+%.1fh".format(diffHours) else "%.1fh".format(diffHours)
        }
        val dayStr = when (dayDelta) {
            0L -> "Today · $offsetStr"
            1L -> "Tomorrow · $offsetStr"
            else -> "Yesterday · $offsetStr"
        }
        return Triple(displayNameFor(zoneId), zoned.format(timeFmt), dayStr)
    }
}

@Composable
internal fun FullscreenFlipClockOverlay(
    mode: FlipStageMode,
    palette: FlipClockPalette,
    font: FlipClockFont,
    use24h: Boolean,
    showSeconds: Boolean,
    showDate: Boolean,
    keepScreenOn: Boolean,
    now: ZonedDateTime,
    timerFirst: String,
    timerSecond: String,
    timerThird: String?,
    statusLabel: String,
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

        DisposableEffect(view, keepScreenOn) {
            val prevKeepOn = view.keepScreenOn
            view.keepScreenOn = keepScreenOn
            val window = (context as? ComponentActivity)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())

            onDispose {
                view.keepScreenOn = prevKeepOn
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showHud = !showHud },
            contentAlignment = Alignment.Center
        ) {
            val isLandscape = maxWidth > maxHeight
            val fontFamily = font.toFontFamily()

            val firstText: String
            val secondText: String
            val thirdText: String?
            val amPm: String?

            if (mode == FlipStageMode.CLOCK) {
                val hr24 = now.hour
                val hr12 = if (hr24 % 12 == 0) 12 else hr24 % 12
                firstText = "%02d".format(if (use24h) hr24 else hr12)
                secondText = "%02d".format(now.minute)
                thirdText = if (showSeconds) "%02d".format(now.second) else null
                amPm = if (use24h) null else if (hr24 < 12) "AM" else "PM"
            } else {
                firstText = timerFirst
                secondText = timerSecond
                thirdText = timerThird
                amPm = null
            }

            val cardCount = if (thirdText != null) 3 else 2
            val tileW = if (isLandscape) {
                ((maxWidth - 100.dp) / cardCount).coerceIn(110.dp, 220.dp)
            } else {
                ((maxWidth - 76.dp) / cardCount).coerceIn(92.dp, 168.dp)
            }
            val tileH = (tileW * 1.12f).coerceAtMost(maxHeight * 0.68f)
            val digitSp = if (isLandscape) (tileW.value * 0.56f).sp else (tileW.value * 0.52f).sp

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 18.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SplitFlapTile(firstText, palette, fontFamily, tileW, tileH, digitSp, amPmBadge = amPm)
                    SplitFlapTile(secondText, palette, fontFamily, tileW, tileH, digitSp)
                    if (thirdText != null) {
                        SplitFlapTile(thirdText, palette, fontFamily, tileW, tileH, digitSp)
                    }
                }
                if (showDate) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val dateStr = remember(now.toLocalDate()) {
                        now.format(DateTimeFormatter.ofPattern("EEEE · MMM dd")).uppercase()
                    }
                    Text(
                        text = if (mode == FlipStageMode.CLOCK) dateStr else "$statusLabel · $dateStr",
                        color = palette.subtleText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp
                    )
                }
            }

            if (showHud) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = onDismiss) {
                        Icon(Icons.Default.FullscreenExit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exit Fullscreen")
                    }
                }
            } else {
                Text(
                    text = "Tap anywhere to exit fullscreen",
                    color = palette.subtleText.copy(alpha = 0.4f),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp)
                )
            }
        }
    }
}

@Composable
internal fun FlipClockCustomizerDialog(
    currentTheme: FlipClockTheme,
    currentFont: FlipClockFont,
    use24h: Boolean,
    showSeconds: Boolean,
    showDate: Boolean,
    keepScreenOn: Boolean,
    onSelectTheme: (FlipClockTheme) -> Unit,
    onSelectFont: (FlipClockFont) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onToggleSeconds: (Boolean) -> Unit,
    onToggleDate: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Flip Clock Style & Display") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Desk Theme", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FlipClockTheme.entries) { theme ->
                            val swatch = FlipClockPalette.from(theme)
                            FilterChip(
                                selected = currentTheme == theme,
                                onClick = { onSelectTheme(theme) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(swatch.digitColor)
                                    )
                                },
                                label = { Text(theme.label) }
                            )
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
                    SettingSwitchRow("Show Seconds Flip Tile", showSeconds, onToggleSeconds)
                    SettingSwitchRow("Show Weekday & Date", showDate, onToggleDate)
                    SettingSwitchRow("Keep Screen Awake on Desk", keepScreenOn, onToggleKeepScreenOn)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
internal fun WorldClockPickerDialog(
    selectedZones: List<String>,
    onToggleZone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("World Clocks (Offline)") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(WorldClockCatalog.ALL_CITIES) { city ->
                    val checked = city.zoneId in selectedZones
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleZone(city.zoneId) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleZone(city.zoneId) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(city.cityName, fontWeight = FontWeight.Medium)
                            Text(
                                text = city.zoneId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
