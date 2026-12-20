package com.focusforge.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Hairline surface card adhering to a 4dp grid with subtle border separation
 * and zero heavy drop shadows or colored glow.
 */
@Composable
fun ForgeCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 26.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val border = BorderStroke(1.dp, Brush.linearGradient(listOf(
        colors.primary.copy(.25f), colors.primary.copy(.055f), colors.onSurface.copy(.12f))))
    val shape = RoundedCornerShape(cornerRadius)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.tactile(.982f),
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(Modifier.background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(.075f), Color.Transparent, MaterialTheme.colorScheme.secondary.copy(.04f)))), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(Modifier.background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(.075f), Color.Transparent, MaterialTheme.colorScheme.secondary.copy(.04f)))), content = content)
        }
    }
}

@Composable
fun ForgeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (action != null) action()
    }
}

@Composable
fun ForgeStatusKeycap(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    dotColor: Color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Clean numbers-first metric tile (tabular numerals, single comparison line, zero icon/sparkline filler).
 */
@Composable
fun ForgeMetricTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    glyph: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    ForgeCard(modifier = modifier, cornerRadius = 18.dp, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (glyph != null) {
                Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary.copy(.11f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(glyph, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = if (value.length > 5) 16.sp else 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Monotonic milestone progression for the calm workshop canvas; never decays on rest days.
 */
object FocusWorkshopStage {
    fun stageFor(cumulativeFocusMinutes: Int): Int = when {
        cumulativeFocusMinutes >= 600 -> 5
        cumulativeFocusMinutes >= 240 -> 4
        cumulativeFocusMinutes >= 90 -> 3
        cumulativeFocusMinutes >= 25 -> 2
        cumulativeFocusMinutes > 0 -> 1
        else -> 0
    }
}

/**
 * Calm non-punitive architectural workbench vignette that completes permanent structural details
 * as lifetime focus intervals accumulate (stages 1..5). Never resets or decays on rest days.
 */
@Composable
fun ForgeWorkshopCanvas(
    cumulativeFocusMinutes: Int,
    isFocusActive: Boolean,
    sessionProgress: Float,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val benchColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val tealColor = MaterialTheme.colorScheme.primary
    val emberColor = MaterialTheme.colorScheme.secondary

    val stage = FocusWorkshopStage.stageFor(cumulativeFocusMinutes)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle drafting grid lines
        val step = 16.dp.toPx()
        var gx = step
        while (gx < w) {
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            gx += step
        }
        var gy = step
        while (gy < h) {
            drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            gy += step
        }

        // Workbench horizon surface
        val deskY = h * 0.78f
        drawLine(benchColor, Offset(w * 0.08f, deskY), Offset(w * 0.92f, deskY), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)

        // Precision focus dial center piece
        val center = Offset(w * 0.5f, h * 0.45f)
        val radius = minOf(w, h) * 0.28f
        drawCircle(
            color = benchColor.copy(alpha = 0.28f),
            radius = radius,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )

        val sweep = if (isFocusActive) {
            (sessionProgress.coerceIn(0.02f, 1f)) * 360f
        } else {
            (stage / 5f).coerceAtLeast(0.08f) * 360f
        }
        drawArc(
            color = if (isFocusActive) emberColor else tealColor,
            startAngle = -90f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )

        // Completed workshop milestones (monotonic geometry: never decays)
        if (stage >= 1) {
            // Draftsman notebook on left of desk
            drawRect(
                color = tealColor.copy(alpha = 0.28f),
                topLeft = Offset(w * 0.14f, deskY - 10.dp.toPx()),
                size = Size(w * 0.16f, 8.dp.toPx())
            )
        }
        if (stage >= 2) {
            // Stacked reference tome on right
            drawRect(
                color = benchColor.copy(alpha = 0.45f),
                topLeft = Offset(w * 0.70f, deskY - 12.dp.toPx()),
                size = Size(w * 0.14f, 10.dp.toPx())
            )
        }
        if (stage >= 3) {
            // Precision caliper / hour hand mark inside dial
            drawLine(
                color = emberColor.copy(alpha = 0.85f),
                start = center,
                end = Offset(center.x + radius * 0.42f, center.y - radius * 0.42f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        if (stage >= 4) {
            // Desk lamp arc at left
            drawLine(
                color = benchColor,
                start = Offset(w * 0.16f, deskY),
                end = Offset(w * 0.12f, h * 0.34f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = emberColor.copy(alpha = 0.55f),
                radius = 5.dp.toPx(),
                center = Offset(w * 0.18f, h * 0.31f)
            )
        }
        if (stage >= 5) {
            // Finished center anvil / core pivot dot
            drawCircle(
                color = tealColor,
                radius = 4.dp.toPx(),
                center = center
            )
        }
    }
}
