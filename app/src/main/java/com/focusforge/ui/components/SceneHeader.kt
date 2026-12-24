package com.focusforge.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SceneHeader(
    title: String, detail: String, modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Daymark()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        actions()
    }
}

@Composable
fun Daymark(modifier: Modifier = Modifier.size(34.dp)) {
    val ink = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val d = size.minDimension
        val stroke = d * .055f
        val horizon = Offset(d * .5f, d * .64f)
        for (i in 0..8) {
            val angle = Math.PI * i / 8
            val ray = Offset(kotlin.math.cos(angle).toFloat(), -kotlin.math.sin(angle).toFloat())
            drawLine(ink, horizon + ray * (d * .32f), horizon + ray * (d * .44f), stroke, StrokeCap.Round)
        }
        drawArc(ink, 180f, 180f, true, horizon - Offset(d * .23f, d * .23f),
            androidx.compose.ui.geometry.Size(d * .46f, d * .46f))
        drawLine(ink, Offset(.19f*d,.78f*d), Offset(.81f*d,.78f*d), stroke, StrokeCap.Round)
    }
}
