package com.focusforge.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.focusforge.data.prefs.AppThemeMode

// Unslop Anodized Ink + Forge Teal + Warm Ember palette tokens
private val InkDeepBg = Color(0xFF0B0D14)
private val InkSurface = Color(0xFF11141C)
private val InkRaised = Color(0xFF1A1E28)
private val InkPrimaryText = Color(0xFFEEF0F5)
private val InkSecondaryText = Color(0xFFA3A9B8)
private val InkHairline = Color(0x1AEEF0F5)

private val ForgeTeal = Color(0xFF80E2C6)
private val ForgeTealDeep = Color(0xFF132D2D)
private val ForgeTealLight = Color(0xFFA7E4DF)
private val WarmEmber = Color(0xFFD97742)
private val WarmEmberLight = Color(0xFFF6D5C0)
private val CalmNegativeDark = Color(0xFFE5484D)

private val LightInkBg = Color(0xFFF3F6F3)
private val LightInkSurface = Color(0xFFFFFFFF)
private val LightInkRaised = Color(0xFFE7EFEB)
private val LightInkText = Color(0xFF111827)
private val LightInkSecondary = Color(0xFF4B5565)
private val LightInkHairline = Color(0x14111827)

private val ForgeTealDark = Color(0xFF0F766E)
private val WarmEmberDark = Color(0xFFB45309)

private val DarkColorScheme = darkColorScheme(
    primary = ForgeTeal,
    onPrimary = Color(0xFF062D27),
    primaryContainer = ForgeTealDeep,
    onPrimaryContainer = ForgeTealLight,
    secondary = WarmEmber,
    onSecondary = Color(0xFF062D27),
    secondaryContainer = Color(0xFF2B1C14),
    onSecondaryContainer = WarmEmberLight,
    tertiary = Color(0xFF4CC38A),
    background = InkDeepBg,
    onBackground = InkPrimaryText,
    surface = InkSurface,
    onSurface = InkPrimaryText,
    surfaceVariant = InkRaised,
    surfaceContainerHighest = InkRaised,
    surfaceContainer = InkSurface,
    onSurfaceVariant = InkSecondaryText,
    outline = InkHairline,
    outlineVariant = InkHairline,
    error = CalmNegativeDark,
    onError = Color(0xFF062D27),
    errorContainer = Color(0xFF2B1316),
    onErrorContainer = Color(0xFFF8B4B8)
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color(0xFF101918),
    surfaceContainerHighest = Color(0xFF142220),
    surfaceContainer = Color(0xFF101918),
    surfaceVariant = Color(0xFF182523)
)

private val LightColorScheme = lightColorScheme(
    primary = ForgeTealDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F3EF),
    onPrimaryContainer = Color(0xFF0D4A44),
    secondary = WarmEmberDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFDECE1),
    onSecondaryContainer = Color(0xFF6B2F08),
    tertiary = Color(0xFF16A34A),
    background = LightInkBg,
    onBackground = LightInkText,
    surface = LightInkSurface,
    onSurface = LightInkText,
    surfaceVariant = LightInkRaised,
    surfaceContainerHighest = LightInkSurface,
    surfaceContainer = LightInkRaised,
    onSurfaceVariant = LightInkSecondary,
    outline = LightInkHairline,
    outlineVariant = LightInkHairline,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

@Composable
fun FocusForgeTheme(
    appThemeMode: AppThemeMode = AppThemeMode.DARK,
    amoledDark: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appThemeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) {
                val base = dynamicDarkColorScheme(context)
                if (amoledDark) base.copy(background = Color.Black, surface = Color(0xFF101918)) else base
            } else {
                dynamicLightColorScheme(context)
            }
        }
        darkTheme -> if (amoledDark) AmoledColorScheme else DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = Shapes(medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp)),
        typography = Typography().run {
            copy(titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.3).sp),
                titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp))
        },
        content = content
    )
}
