package com.focusforge.ui.focus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class FlipClockPalette(
    val background: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val hingeLine: Color,
    val digitColor: Color,
    val subtleText: Color,
    val accent: Color,
    val chipContainer: Color,
    val isLightSurface: Boolean = false
) {
    companion object {
        fun from(theme: FlipClockTheme): FlipClockPalette = when (theme) {
            FlipClockTheme.AURORA -> FlipClockPalette(
                Color(0xFF031E25), Color(0xFF144B51), Color(0xFF083238), Color(0xFF01191E),
                Color(0xFFBDFFE4), Color(0xFF9CDDD6), Color(0xFF74FFB4), Color(0xFF113A43))
            FlipClockTheme.ORCHID -> FlipClockPalette(
                Color(0xFF1D1028), Color(0xFF52295C), Color(0xFF371B44), Color(0xFF150A1C),
                Color(0xFFFFDFEC), Color(0xFFDFBCED), Color(0xFFFFA2C8), Color(0xFF422249))
            FlipClockTheme.MIDNIGHT -> FlipClockPalette(
                background = Color(0xFF000000),
                cardTop = Color(0xFF20313B),
                cardBottom = Color(0xFF15232E),
                hingeLine = Color(0xFF000000),
                digitColor = Color(0xFFFFF4DF),
                subtleText = Color(0xFFD8E7E5),
                accent = Color(0xFF64FFDA),
                chipContainer = Color(0xFF0A1923)
            )
            FlipClockTheme.PAPER_LIGHT -> FlipClockPalette(
                background = Color(0xFFF4F4F6),
                cardTop = Color(0xFFFFFFFF),
                cardBottom = Color(0xFFFAFAFC),
                hingeLine = Color(0xFFE6E6EB),
                digitColor = Color(0xFF222225),
                subtleText = Color(0xFF52525B),
                accent = Color(0xFF0F766E),
                chipContainer = Color(0xFFE4E4E8),
                isLightSurface = true
            )
            FlipClockTheme.WARM_CREAM -> FlipClockPalette(
                background = Color(0xFFF6E9CE),
                cardTop = Color(0xFFFFFDF7),
                cardBottom = Color(0xFFFCF7EC),
                hingeLine = Color(0xFFEEDDC0),
                digitColor = Color(0xFF262626),
                subtleText = Color(0xFF57534E),
                accent = Color(0xFFB45309),
                chipContainer = Color(0xFFE9D8B8),
                isLightSurface = true
            )
            FlipClockTheme.CORAL_BEACH -> FlipClockPalette(
                background = Color(0xFFFF8B7B),
                cardTop = Color(0xFF0B4F5E),
                cardBottom = Color(0xFF094452),
                hingeLine = Color(0xFFFF8B7B),
                digitColor = Color(0xFFECEFF1),
                subtleText = Color(0xFFE0F2F1),
                accent = Color(0xFF80CBC4),
                chipContainer = Color(0xFF083A45)
            )
            FlipClockTheme.CRIMSON_MOON -> FlipClockPalette(
                background = Color(0xFF2B0709),
                cardTop = Color(0xFF1B1B1D),
                cardBottom = Color(0xFF171719),
                hingeLine = Color(0xFF2B0709),
                digitColor = Color(0xFFDF2B2B),
                subtleText = Color(0xFFE57373),
                accent = Color(0xFFFF6B6B),
                chipContainer = Color(0xFF221012)
            )
            FlipClockTheme.INDIGO_NIGHT -> FlipClockPalette(
                background = Color(0xFF17163E),
                cardTop = Color(0xFF2B3066),
                cardBottom = Color(0xFF242958),
                hingeLine = Color(0xFF17163E),
                digitColor = Color(0xFFFAF0CA),
                subtleText = Color(0xFFE9DEC0),
                accent = Color(0xFFFDE68A),
                chipContainer = Color(0xFF1F234B)
            )
            FlipClockTheme.TEAL_ALPINE -> FlipClockPalette(
                background = Color(0xFF245B6E),
                cardTop = Color(0xFF0E3341),
                cardBottom = Color(0xFF0B2A36),
                hingeLine = Color(0xFF245B6E),
                digitColor = Color(0xFFC2F5FF),
                subtleText = Color(0xFFA5E1ED),
                accent = Color(0xFF67E8F9),
                chipContainer = Color(0xFF113E4E)
            )
            FlipClockTheme.WINTER_SLEIGH -> FlipClockPalette(
                background = Color(0xFF0B152A),
                cardTop = Color(0xFF1B263B),
                cardBottom = Color(0xFF162033),
                hingeLine = Color(0xFF0B152A),
                digitColor = Color(0xFFEFF4FA),
                subtleText = Color(0xFFCBD5E1),
                accent = Color(0xFF93C5FD),
                chipContainer = Color(0xFF131D30)
            )
            FlipClockTheme.RETRO_AMBER -> FlipClockPalette(
                background = Color(0xFF0D0906),
                cardTop = Color(0xFF1E1610),
                cardBottom = Color(0xFF17110C),
                hingeLine = Color(0xFF0D0906),
                digitColor = Color(0xFFFFB347),
                subtleText = Color(0xFFD6A36E),
                accent = Color(0xFFFF9800),
                chipContainer = Color(0xFF241A12)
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
 * Vector scenery layer matching Flip Clock: World Clock illustrated desk themes.
 * Uses pure Canvas geometry for instant offline rendering with zero bitmap overhead.
 */
@Composable
fun FlipClockBackdropCanvas(
    theme: FlipClockTheme,
    palette: FlipClockPalette,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.background(palette.background)) {
        val w = size.width
        val h = size.height
        when (theme) {
            FlipClockTheme.AURORA -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF051425), palette.background, Color(0xFF0C4041))))
                repeat(6) { i ->
                    val y = h * (.63f + i * .065f)
                    val ribbon = Path().apply {
                        moveTo(0f, y)
                        cubicTo(w * .43f, y - h * .5f, w * .74f, y + h * .25f, w, y - h * .52f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(ribbon, Brush.verticalGradient(
                        listOf(Color(0x227B9AFF), Color(0x1902EBB9), Color.Transparent),
                        startY = y - h * .48f, endY = y + h * .12f))
                }
                repeat(40) { i ->
                    drawCircle(Color.White.copy(alpha = .32f), w * .0014f,
                        Offset(w * ((i * 47) % 101) / 101f, h * ((i * 31) % 59) / 100f))
                }
            }
            FlipClockTheme.ORCHID -> {
                drawRect(Brush.radialGradient(listOf(Color(0xFF68395F), palette.background),
                    center = Offset(w * .18f, h), radius = w * .83f))
                repeat(8) { i ->
                    val petal = Path().apply {
                        moveTo(w * .74f, h * 1.08f)
                        cubicTo(w * (.25f + i * .11f), h * .81f, w * (.05f + i * .18f),
                            h * (.58f - i * .046f), w * .74f, h * 1.08f)
                        close()
                    }
                    drawPath(petal, Color(0x16FFC1E4))
                }
            }
            FlipClockTheme.CORAL_BEACH -> {
                // Warm sunset sky subtle glow
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFF7F6E), Color(0xFFFF9685))
                    )
                )
                // Bright sun + clouds in top corner
                drawCircle(
                    color = Color(0xFFFFF8E1),
                    radius = w * 0.11f,
                    center = Offset(w * 0.17f, h * 0.11f)
                )
                drawCircle(
                    color = Color(0x55FFF8E1),
                    radius = w * 0.145f,
                    center = Offset(w * 0.17f, h * 0.11f)
                )
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = w * 0.04f, center = Offset(w * 0.56f, h * 0.08f))
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = w * 0.05f, center = Offset(w * 0.61f, h * 0.075f))
                drawCircle(color = Color.White.copy(alpha = 0.85f), radius = w * 0.035f, center = Offset(w * 0.66f, h * 0.082f))
                // Ocean water & sand wave at bottom
                val seaPath = Path().apply {
                    moveTo(0f, h * 0.84f)
                    quadraticTo(w * 0.35f, h * 0.78f, w * 0.72f, h * 0.89f)
                    lineTo(w, h * 0.86f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(seaPath, color = Color(0xFF4FB3BF))
                val sandPath = Path().apply {
                    moveTo(0f, h * 0.90f)
                    quadraticTo(w * 0.42f, h * 0.85f, w, h * 0.94f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(sandPath, color = Color(0xFFFFE0B2))
            }
            FlipClockTheme.CRIMSON_MOON -> {
                // Glowing full moon in top right
                drawCircle(
                    color = Color(0x33FDE68A),
                    radius = w * 0.14f,
                    center = Offset(w * 0.84f, h * 0.16f)
                )
                drawCircle(
                    color = Color(0xFFF6E58D),
                    radius = w * 0.085f,
                    center = Offset(w * 0.84f, h * 0.16f)
                )
                // Dark crimson pine silhouettes along bottom
                drawPineSilhouettes(
                    w = w,
                    h = h,
                    treeColor = Color(0xFF470C11),
                    foregroundColor = Color(0xFF631218)
                )
            }
            FlipClockTheme.INDIGO_NIGHT -> {
                drawStarsAndMoon(w = w, h = h, moonCenter = Offset(w * 0.84f, h * 0.16f), moonColor = Color(0xFFFAF0CA))
                drawPineSilhouettes(
                    w = w,
                    h = h,
                    treeColor = Color(0xFF1F1E52),
                    foregroundColor = Color(0xFF121133)
                )
            }
            FlipClockTheme.TEAL_ALPINE -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF2B677B), Color(0xFF1F4E5F))
                    )
                )
                drawCircle(
                    color = Color(0x40E0F7FA),
                    radius = w * 0.09f,
                    center = Offset(w * 0.16f, h * 0.14f)
                )
                drawPineSilhouettes(
                    w = w,
                    h = h,
                    treeColor = Color(0xFF123845),
                    foregroundColor = Color(0xFF0A242E)
                )
            }
            FlipClockTheme.WINTER_SLEIGH -> {
                drawStarsAndMoon(w = w, h = h, moonCenter = Offset(w * 0.82f, h * 0.16f), moonColor = Color(0xFFF8FAFC))
                val snowHill = Path().apply {
                    moveTo(0f, h * 0.84f)
                    quadraticTo(w * 0.35f, h * 0.78f, w * 0.7f, h * 0.86f)
                    quadraticTo(w * 0.88f, h * 0.89f, w, h * 0.83f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(snowHill, color = Color(0xFFD8E4F0))
                drawPineSilhouettes(
                    w = w,
                    h = h,
                    treeColor = Color(0xFF2B3D54),
                    foregroundColor = Color(0xFF1B283A)
                )
            }
            else -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarsAndMoon(
    w: Float,
    h: Float,
    moonCenter: Offset,
    moonColor: Color
) {
    val stars = listOf(
        0.12f to 0.09f, 0.28f to 0.05f, 0.44f to 0.12f, 0.62f to 0.07f,
        0.18f to 0.24f, 0.71f to 0.23f, 0.91f to 0.29f, 0.08f to 0.42f,
        0.92f to 0.56f, 0.36f to 0.88f
    )
    stars.forEachIndexed { idx, (sx, sy) ->
        drawCircle(
            color = moonColor.copy(alpha = if (idx % 2 == 0) 0.55f else 0.3f),
            radius = if (idx % 3 == 0) 2.5f else 1.5f,
            center = Offset(w * sx, h * sy)
        )
    }
    drawCircle(color = moonColor.copy(alpha = 0.22f), radius = w * 0.13f, center = moonCenter)
    drawCircle(color = moonColor, radius = w * 0.08f, center = moonCenter)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPineSilhouettes(
    w: Float,
    h: Float,
    treeColor: Color,
    foregroundColor: Color
) {
    val trees = listOf(0.06f to 0.12f, 0.16f to 0.16f, 0.27f to 0.11f, 0.76f to 0.13f, 0.88f to 0.18f, 0.96f to 0.12f)
    trees.forEach { (tx, heightRatio) ->
        val cx = w * tx
        val base = h * 0.96f
        val peak = h * (0.95f - heightRatio)
        val halfW = w * 0.055f
        val tree = Path().apply {
            moveTo(cx, peak)
            lineTo(cx - halfW, base)
            lineTo(cx + halfW, base)
            close()
        }
        drawPath(tree, color = treeColor)
    }
    val hill = Path().apply {
        moveTo(0f, h * 0.92f)
        quadraticTo(w * 0.5f, h * 0.88f, w, h * 0.93f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hill, color = foregroundColor)
}

/**
 * Unified 2-digit split-flap card modeling com.wssc.simpleclock ("Flip Clock: World Clock"):
 * Smooth rounded matte card, crisp horizontal center gap, centered top label (date or weekday),
 * optional bottom-left AM/PM indicator, and optional bottom-right corner seconds.
 */
@Composable
fun SplitFlapTile(
    valueText: String,
    palette: FlipClockPalette,
    fontFamily: FontFamily,
    tileWidth: Dp,
    tileHeight: Dp,
    fontSize: TextUnit,
    headerText: String? = null,
    amPmBadge: String? = null,
    cornerSecondsText: String? = null,
    onFlipTick: (() -> Unit)? = null
) {
    var currentVal by remember { mutableStateOf(valueText) }
    var previousVal by remember { mutableStateOf(valueText) }
    val anim = remember { Animatable(1f) }
    val density = LocalDensity.current.density
    val latestOnFlip by rememberUpdatedState(onFlipTick)

    LaunchedEffect(valueText) {
        if (valueText != currentVal) {
            previousVal = currentVal
            currentVal = valueText
            latestOnFlip?.invoke()
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
            )
        }
    }

    val progress = anim.value
    val isFlipping = progress < 0.999f
    val cornerDp = (tileWidth * 0.135f).coerceIn(14.dp, 34.dp)
    val shape = RoundedCornerShape(cornerDp)
    val headerSp = (tileWidth.value * 0.088f).coerceIn(11f, 18f).sp
    val cornerSp = (tileWidth.value * 0.115f).coerceIn(12f, 24f).sp
    val innerPadV = (tileHeight * 0.065f).coerceIn(6.dp, 18.dp)
    val innerPadH = (tileWidth * 0.08f).coerceIn(8.dp, 22.dp)

    Box(
        modifier = Modifier
            .width(tileWidth)
            .height(tileHeight)
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        // Static top half shows incoming value behind the falling top flap
        FlapHalfSurface(
            text = currentVal,
            isTop = true,
            palette = palette,
            fontFamily = fontFamily,
            fontSize = fontSize,
            foldShadowAlpha = 0f
        )

        // Static bottom half holds previous value until bottom flap completes
        FlapHalfSurface(
            text = if (isFlipping) previousVal else currentVal,
            isTop = false,
            palette = palette,
            fontFamily = fontFamily,
            fontSize = fontSize,
            foldShadowAlpha = 0f
        )

        // Animated falling top leaf (0 -> -90 deg)
        if (isFlipping && progress < 0.5f) {
            val phase = progress * 2f
            val topAngle = -phase * 90f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        rotationX = topAngle
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        cameraDistance = 16f * density
                    }
            ) {
                FlapHalfSurface(
                    text = previousVal,
                    isTop = true,
                    palette = palette,
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    foldShadowAlpha = phase * 0.22f
                )
            }
        }

        // Animated unfolding bottom leaf (+90 -> 0 deg)
        if (isFlipping && progress >= 0.5f) {
            val phase = (progress - 0.5f) * 2f
            val bottomAngle = (1f - phase) * 90f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        rotationX = bottomAngle
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        cameraDistance = 16f * density
                    }
            ) {
                FlapHalfSurface(
                    text = currentVal,
                    isTop = false,
                    palette = palette,
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    foldShadowAlpha = (1f - phase) * 0.22f
                )
            }
        }

        // Centered top date / weekday caption inside card (exact shot_0 / shot_2 placement)
        if (!headerText.isNullOrBlank()) {
            Text(
                text = headerText,
                color = palette.subtleText,
                fontSize = headerSp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = innerPadV)
            )
        }

        // Bottom-left AM / PM inside hour card (exact shot_4 placement)
        if (!amPmBadge.isNullOrBlank()) {
            Text(
                text = amPmBadge,
                color = palette.subtleText,
                fontSize = cornerSp * 0.85f,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = innerPadH, bottom = innerPadV)
            )
        }

        // Bottom-right corner seconds inside minute card (exact shot_0 / shot_1 / shot_2 placement)
        if (!cornerSecondsText.isNullOrBlank()) {
            Text(
                text = cornerSecondsText,
                color = palette.digitColor.copy(alpha = 0.88f),
                fontSize = cornerSp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = innerPadH, bottom = innerPadV)
            )
        }

        // Split line and two recessed hinge pins
        val splitHeight = if (palette.isLightSurface) 1.5.dp else 2.5.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(splitHeight)
                .background(palette.hingeLine)
                .align(Alignment.Center)
        )
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension * .015f
            for (x in listOf(size.width * .055f, size.width * .945f)) {
                val middle = center.y
                drawLine(palette.hingeLine, Offset(x, middle - 2*r), Offset(x, middle + 2*r), r * 2, StrokeCap.Round)
                drawLine(palette.subtleText.copy(.48f), Offset(x, middle - 1.55f*r), Offset(x, middle + 1.55f*r), r * .7f, StrokeCap.Round)
            }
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
    foldShadowAlpha: Float
) {
    val clipShape = if (isTop) TopHalfShape else BottomHalfShape
    val baseColor = if (isTop) palette.cardTop else palette.cardBottom

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(clipShape)
            .background(Brush.verticalGradient(listOf(
                androidx.compose.ui.graphics.lerp(baseColor, Color.White, if (isTop) .065f else .02f),
                baseColor,
                androidx.compose.ui.graphics.lerp(baseColor, Color.Black, .08f)
            ))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = palette.digitColor,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Black,
            fontSize = fontSize,
            letterSpacing = (-2).sp,
            maxLines = 1,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                fontFeatureSettings = "tnum"
            )
        )
        if (foldShadowAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = foldShadowAlpha))
            )
        }
    }
}

/**
 * Minimalist Swiss/Desk Analog Clock Dial modeling Simple Flip Clock's analog faces (shot_6, shot_7, shot_9):
 * Rounded dark/light housing, high-contrast circle face, 1-12 numerals, and golden sweep second hand.
 */
@Composable
fun SimpleAnalogClockDial(
    now: ZonedDateTime,
    palette: FlipClockPalette,
    showSeconds: Boolean,
    dialSize: Dp,
    modifier: Modifier = Modifier
) {
    val isLight = palette.isLightSurface
    val housingColor = if (isLight) palette.cardTop else Color(0xFF141416)
    val dialFaceColor = if (isLight) Color(0xFFFAFAFC) else palette.cardTop
    val handColor = palette.digitColor
    val tickColor = palette.subtleText
    val goldSecondColor = Color(0xFFFACC15)

    val hours = (now.hour % 12) + now.minute / 60f
    val minutes = now.minute + now.second / 60f
    val seconds = now.second.toFloat()

    Canvas(
        modifier = modifier
            .size(dialSize)
            .clip(RoundedCornerShape((dialSize * 0.22f)))
            .background(housingColor)
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.43f

        // Circular clock dial inside rounded housing
        drawCircle(color = dialFaceColor, radius = radius, center = center)

        // 60 minute ticks + 12 emphasized hour ticks
        for (i in 0 until 60) {
            val angleRad = Math.toRadians((i * 6.0) - 90.0)
            val isHour = i % 5 == 0
            val innerR = radius * if (isHour) 0.87f else 0.91f
            val outerR = radius * 0.95f
            drawLine(
                color = if (isHour) handColor.copy(alpha = 0.85f) else tickColor.copy(alpha = 0.45f),
                start = Offset(
                    x = center.x + (cos(angleRad) * innerR).toFloat(),
                    y = center.y + (sin(angleRad) * innerR).toFloat()
                ),
                end = Offset(
                    x = center.x + (cos(angleRad) * outerR).toFloat(),
                    y = center.y + (sin(angleRad) * outerR).toFloat()
                ),
                strokeWidth = if (isHour) 2.2.dp.toPx() else 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Crisp 1-12 numerals inside tick ring
        val textPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(
                235,
                (handColor.red * 255).toInt(),
                (handColor.green * 255).toInt(),
                (handColor.blue * 255).toInt()
            )
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = radius * 0.21f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        val numRadius = radius * 0.72f
        val fontMetrics = textPaint.fontMetrics
        val textBaselineOffset = -(fontMetrics.ascent + fontMetrics.descent) / 2f
        for (h in 1..12) {
            val angleRad = Math.toRadians((h * 30.0) - 90.0)
            val nx = center.x + (cos(angleRad) * numRadius).toFloat()
            val ny = center.y + (sin(angleRad) * numRadius).toFloat() + textBaselineOffset
            drawContext.canvas.nativeCanvas.drawText(h.toString(), nx, ny, textPaint)
        }

        // Hour hand
        val hourAngle = ((hours * 30f) - 90f) * (PI.toFloat() / 180f)
        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                x = center.x + cos(hourAngle) * radius * 0.50f,
                y = center.y + sin(hourAngle) * radius * 0.50f
            ),
            strokeWidth = (radius * 0.065f).coerceAtLeast(4f),
            cap = StrokeCap.Round
        )

        // Minute hand
        val minAngle = ((minutes * 6f) - 90f) * (PI.toFloat() / 180f)
        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                x = center.x + cos(minAngle) * radius * 0.76f,
                y = center.y + sin(minAngle) * radius * 0.76f
            ),
            strokeWidth = (radius * 0.045f).coerceAtLeast(3f),
            cap = StrokeCap.Round
        )

        // Signature golden sweep second hand + hollow ring
        if (showSeconds) {
            val secAngle = ((seconds * 6f) - 90f) * (PI.toFloat() / 180f)
            drawLine(
                color = goldSecondColor,
                start = Offset(
                    x = center.x - cos(secAngle) * radius * 0.16f,
                    y = center.y - sin(secAngle) * radius * 0.16f
                ),
                end = Offset(
                    x = center.x + cos(secAngle) * radius * 0.86f,
                    y = center.y + sin(secAngle) * radius * 0.86f
                ),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(color = dialFaceColor, radius = radius * 0.045f, center = center)
            drawCircle(
                color = goldSecondColor,
                radius = radius * 0.045f,
                center = center,
                style = Stroke(width = 2.2.dp.toPx())
            )
        } else {
            drawCircle(color = handColor, radius = radius * 0.04f, center = center)
        }
    }
}
