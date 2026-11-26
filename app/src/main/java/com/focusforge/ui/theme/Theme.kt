package com.focusforge.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FocusTeal = Color(0xFF64FFDA)
private val FocusTealDark = Color(0xFF00BFA5)
private val DarkBackground = Color(0xFF0D0D12)
private val DarkSurface = Color(0xFF161925)
private val DarkSurfaceVariant = Color(0xFF1E2233)

private val DarkColorScheme = darkColorScheme(
    primary = FocusTeal,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF003D33),
    onPrimaryContainer = FocusTeal,
    secondary = Color(0xFFBB86FC),
    onSecondary = Color.Black,
    background = DarkBackground,
    onBackground = Color.White,
    surface = DarkSurface,
    onSurface = Color.White,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color.White.copy(alpha = 0.72f),
    error = Color(0xFFFF6B6B),
    onError = Color.Black
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = Color.Black,
    surface = Color(0xFF0A0A0E),
    surfaceVariant = Color(0xFF14141C)
)

private val LightColorScheme = lightColorScheme(
    primary = FocusTealDark,
    onPrimary = Color.White,
    primaryContainer = FocusTeal.copy(alpha = 0.22f),
    onPrimaryContainer = Color(0xFF003D33),
    secondary = Color(0xFF6200EE),
    onSecondary = Color.White,
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF1A1A2E),
    surface = Color.White,
    onSurface = Color(0xFF1A1A2E),
    surfaceVariant = Color(0xFFF0F0F5),
    onSurfaceVariant = Color(0xFF49454F)
)

@Composable
fun FocusForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledDark: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) {
                val base = dynamicDarkColorScheme(context)
                if (amoledDark) base.copy(background = Color.Black, surface = Color(0xFF0A0A0E)) else base
            } else {
                dynamicLightColorScheme(context)
            }
        }
        darkTheme -> if (amoledDark) AmoledColorScheme else DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
