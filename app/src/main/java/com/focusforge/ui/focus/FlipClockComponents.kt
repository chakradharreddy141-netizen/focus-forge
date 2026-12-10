package com.focusforge.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusforge.data.prefs.FlipClockFont
import com.focusforge.data.prefs.FlipClockTheme

data class FlipClockPalette(
    val background: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val hingeLine: Color,
    val digitColor: Color,
    val subtleText: Color,
    val accent: Color,
    val chipContainer: Color
) {
    companion object {
        fun from(theme: FlipClockTheme): FlipClockPalette = when (theme) {
            FlipClockTheme.MIDNIGHT -> FlipClockPalette(
                background = Color(0xFF050506),
                cardTop = Color(0xFF19191D),
                cardBottom = Color(0xFF141417),
                cardBorder = Color(0xFF28282F),
                hingeLine = Color(0xFF060608),
                digitColor = Color(0xFFF4F4F5),
                subtleText = Color(0xFFA1A1AA),
                accent = Color(0xFF64FFDA),
                chipContainer = Color(0xFF18181C)
            )
            FlipClockTheme.PAPER_LIGHT -> FlipClockPalette(
                background = Color(0xFFF3EFE6),
                cardTop = Color(0xFFFFFFFF),
                cardBottom = Color(0xFFF7F4EE),
                cardBorder = Color(0xFFDCD6CA),
                hingeLine = Color(0xFFD0C9BB),
                digitColor = Color(0xFF18181B),
                subtleText = Color(0xFF52525B),
                accent = Color(0xFF0F766E),
                chipContainer = Color(0xFFEAE4D7)
            )
            FlipClockTheme.RETRO_AMBER -> FlipClockPalette(
                background = Color(0xFF0E0A07),
                cardTop = Color(0xFF211811),
                cardBottom = Color(0xFF1A120C),
                cardBorder = Color(0xFF3A291C),
                hingeLine = Color(0xFF090604),
                digitColor = Color(0xFFFFB347),
                subtleText = Color(0xFFD6A36E),
                accent = Color(0xFFFF9800),
                chipContainer = Color(0xFF231912)
            )
            FlipClockTheme.SAGE_FOCUS -> FlipClockPalette(
                background = Color(0xFF08110F),
                cardTop = Color(0xFF132420),
                cardBottom = Color(0xFF0F1D1A),
                cardBorder = Color(0xFF1F3832),
                hingeLine = Color(0xFF050B09),
                digitColor = Color(0xFF64FFDA),
                subtleText = Color(0xFF94C9BC),
                accent = Color(0xFF4ADE80),
                chipContainer = Color(0xFF13221E)
            )
            FlipClockTheme.SLATE_INK -> FlipClockPalette(
                background = Color(0xFF0B1120),
                cardTop = Color(0xFF1E293B),
                cardBottom = Color(0xFF172030),
                cardBorder = Color(0xFF334155),
                hingeLine = Color(0xFF090F1D),
                digitColor = Color(0xFFF1F5F9),
                subtleText = Color(0xFF94A3B8),
                accent = Color(0xFF60A5FA),
                chipContainer = Color(0xFF192234)
            )
        }
    }
}

fun FlipClockFont.toFontFamily(): FontFamily = when (this) {
    FlipClockFont.CLASSIC -> FontFamily.SansSerif
    FlipClockFont.MODERN -> FontFamily.Default
    FlipClockFont.MONO -> FontFamily.Monospace
}

private val TopHalfShape = GenericShape { size, _ ->
    addRect(Rect(0f, 0f, size.width, size.height / 2f))
}

private val BottomHalfShape = GenericShape { size, _ ->
    addRect(Rect(0f, size.height / 2f, size.width, size.height))
}

/**
 * True mechanical 3D split-flap tile modeled after Simple Flip Clock (com.wssc.simpleclock).
 * Animates top leaf folding down (-90deg) and bottom leaf unfolding (+90deg -> 0deg) on value change.
 */
@Composable
fun SplitFlapTile(
    valueText: String,
    palette: FlipClockPalette,
    fontFamily: FontFamily,
    tileWidth: Dp,
    tileHeight: Dp,
    fontSize: TextUnit,
    amPmBadge: String? = null,
    bottomCaption: String? = null
) {
    var currentVal by remember { mutableStateOf(valueText) }
    var previousVal by remember { mutableStateOf(valueText) }
    val anim = remember { Animatable(1f) }
    val density = LocalDensity.current.density

    LaunchedEffect(valueText) {
        if (valueText != currentVal) {
            previousVal = currentVal
            currentVal = valueText
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val progress = anim.value
    val isFlipping = progress < 0.999f
    val shape = RoundedCornerShape(16.dp)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(tileWidth)
                .height(tileHeight)
                .clip(shape)
                .border(1.dp, palette.cardBorder, shape),
            contentAlignment = Alignment.Center
        ) {
            // Static top half shows incoming value under the falling flap
            FlapHalfSurface(
                text = currentVal,
                isTop = true,
                palette = palette,
                fontFamily = fontFamily,
                fontSize = fontSize,
                amPmBadge = amPmBadge
            )

            // Static bottom half retains previous value until bottom flap settles
            FlapHalfSurface(
                text = if (isFlipping) previousVal else currentVal,
                isTop = false,
                palette = palette,
                fontFamily = fontFamily,
                fontSize = fontSize,
                amPmBadge = null
            )

            // Animated top leaf folding downward (0 -> -90 deg)
            if (isFlipping && progress < 0.5f) {
                val topAngle = -(progress * 2f) * 90f
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            rotationX = topAngle
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            cameraDistance = 14f * density
                        }
                ) {
                    FlapHalfSurface(
                        text = previousVal,
                        isTop = true,
                        palette = palette,
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        amPmBadge = amPmBadge
                    )
                }
            }

            // Animated bottom leaf unfolding downward (+90 -> 0 deg)
            if (isFlipping && progress >= 0.5f) {
                val bottomAngle = (1f - (progress - 0.5f) * 2f) * 90f
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            rotationX = bottomAngle
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            cameraDistance = 14f * density
                        }
                ) {
                    FlapHalfSurface(
                        text = currentVal,
                        isTop = false,
                        palette = palette,
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        amPmBadge = null
                    )
                }
            }

            // Horizontal mechanical hinge split seam + left/right metal hinge tabs
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.hingeLine)
                    .align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(10.dp)
                    .background(palette.cardBorder)
                    .align(Alignment.CenterStart)
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(10.dp)
                    .background(palette.cardBorder)
                    .align(Alignment.CenterEnd)
            )
        }

        if (!bottomCaption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = bottomCaption,
                color = palette.subtleText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
private fun FlapHalfSurface(
    text: String,
    isTop: Boolean,
    palette: FlipClockPalette,
    fontFamily: FontFamily,
    fontSize: TextUnit,
    amPmBadge: String?
) {
    val clipShape = if (isTop) TopHalfShape else BottomHalfShape
    val brush = if (isTop) {
        Brush.verticalGradient(listOf(palette.cardTop.copy(alpha = 0.96f), palette.cardTop))
    } else {
        Brush.verticalGradient(listOf(palette.cardBottom, palette.cardBottom.copy(alpha = 0.94f)))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(clipShape)
            .background(brush),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = palette.digitColor,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            maxLines = 1,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                fontFeatureSettings = "tnum"
            )
        )
        if (isTop && !amPmBadge.isNullOrBlank()) {
            Text(
                text = amPmBadge,
                color = palette.subtleText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 8.dp)
            )
        }
    }
}
