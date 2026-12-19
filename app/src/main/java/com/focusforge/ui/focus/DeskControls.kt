package com.focusforge.ui.focus

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.sin

internal class DeskDnd(val label: String, val on: Boolean, val toggle: () -> Unit)

@Composable
internal fun rememberDeskControls(second: Int): DeskDnd {
    val host = LocalActivity.current ?: return DeskDnd("DND unavailable", false) {}
    val manager = remember(host) { host.getSystemService(NotificationManager::class.java)!! }
    var owned by remember { mutableStateOf(false) }
    val all = NotificationManager.INTERRUPTION_FILTER_ALL
    val alarms = NotificationManager.INTERRUPTION_FILTER_ALARMS
    var filter by remember { mutableIntStateOf(manager.currentInterruptionFilter) }
    LaunchedEffect(second) {
        filter = manager.currentInterruptionFilter
        if (filter != alarms && Build.VERSION.SDK_INT < 35) owned = false
    }
    fun release() {
        if (owned && manager.isNotificationPolicyAccessGranted &&
            (Build.VERSION.SDK_INT >= 35 || manager.currentInterruptionFilter == alarms)
        ) manager.setInterruptionFilter(all)
        owned = false
    }
    DisposableEffect(host) {
        val previous = host.requestedOrientation
        host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        onDispose {
            host.requestedOrientation = previous
            runCatching { release() }
        }
    }
    val label = when {
        owned -> "DND · On"
        filter != all -> "DND · System"
        else -> "DND · Off"
    }
    return DeskDnd(label, owned || filter != all) {
        runCatching {
            when {
                owned -> release()
                manager.currentInterruptionFilter != all ->
                    Toast.makeText(host, "Do Not Disturb is already managed by Android", Toast.LENGTH_SHORT).show()
                !manager.isNotificationPolicyAccessGranted ->
                    host.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                else -> {
                    manager.setInterruptionFilter(alarms)
                    owned = true
                }
            }
            filter = manager.currentInterruptionFilter
        }.onFailure { Toast.makeText(host, "Couldn’t change Do Not Disturb", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
internal fun Horizon(palette: FlipClockPalette, second: Int, seconds: Boolean, modifier: Modifier = Modifier.fillMaxSize(), compact: Boolean = false) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val light = palette.isLightSurface
        val glow = if (light) Color(0xFFFF9F54) else Color(0xFF72DFCC)
        val landscape = w > h
        val orb = when {
            compact -> Offset(w * .62f, h * .90f)
            landscape -> Offset(w * .114f, h * .81f)
            else -> Offset(w * .072f, h * .858f)
        }
        if (!light) drawRect(Brush.verticalGradient(listOf(Color(0xFF071421), Color(0xFF193949), Color(0xFF597872))))
        drawRect(Brush.radialGradient(listOf(glow.copy(.34f), Color.Transparent), orb, size.minDimension * .84f))
        drawCircle(glow.copy(.88f), size.minDimension * (if (landscape) .058f else .032f), orb)
        if (!light) repeat(70) { i ->
            drawCircle(Color.White.copy(.12f + (i % 6) * .06f), (.45f + (i % 3) * .23f).dp.toPx(),
                Offset(w * ((i * 73 + 11) % 101) / 101f, h * ((i * 43 + 2) % 103) / 125f))
        }
        repeat(4) { layer ->
            val path = Path().apply {
                moveTo(0f, h)
                for (step in 0..140) {
                    val x = step / 140f
                    val slope = sin(x * 9f + layer * 2f) * .036f + sin(x * 22f + layer) * .013f
                    lineTo(x * w, h * ((if (compact) .89f else .85f) + layer * .036f + slope))
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, if (light) Color(0xFF82422B).copy(.13f) else Color(0xFF071B26).copy(.44f))
        }
        if (seconds) repeat(60) { tick ->
            val x = w * (.22f + .56f * tick / 59f)
            val bottom = h - 13.dp.toPx()
            val length = (if (tick == second) 12 else if (tick % 5 == 0) 7 else 4).dp.toPx()
            drawLine(if (tick <= second) glow else palette.digitColor.copy(.3f),
                Offset(x, bottom), Offset(x, bottom - length), 1.4.dp.toPx())
        }
    }
}
