package com.focusforge.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.focusforge.ui.components.tactile
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ConnectionDial(access: Boolean, overlays: Boolean, running: Boolean, open: () -> Unit) {
    val count = listOf(access, overlays).count { it }
    val live = access && overlays && running
    val ink by animateColorAsState(if (live) Color(0xFF95E5C9) else Color(0xFFFFD19A), label = "Permission state")
    val arc by animateFloatAsState(count / 2f, label = "Permissions")
    val title = when {
        live -> "Connected"
        !access -> "Accessibility off"
        !overlays -> "Allow overlays"
        else -> "Reconnect"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(if (live) Color(0xFF15483F) else Color(0xFF463325), Color(0xFF141D25))))
        .tactile().clickable(onClickLabel = "Review blocking access", onClick = open)
        .padding(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("BLOCKING ACCESS", color = ink, letterSpacing = 1.4.sp, style = MaterialTheme.typography.labelSmall)
            Text(title, fontFamily = FontFamily.Serif, fontSize = 27.sp, lineHeight = 30.sp, color = Color.White)
            Text(if (live) "Review permissions  →" else "Check setup  →", color = ink, style = MaterialTheme.typography.labelLarge)
        }
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(78.dp)) {
                val radius = size.width * .48f
                repeat(32) { i ->
                    val a = Math.toRadians(i * 7.5 + 153)
                    val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                    drawLine(if (i < arc * 32) ink else Color.White.copy(.25f),
                        center + dir * radius, center + dir * (radius - (if (i % 4 == 0) 8 else 4).dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                }
                drawCircle(ink.copy(.2f), radius * .68f, style = Stroke(1.dp.toPx()))
            }
            Text("$count/2", color = Color.White, fontSize = 16.sp)
        }
    }
}
