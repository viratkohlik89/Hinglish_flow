package com.hinglishflow.android.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.hinglishflow.android.data.ThemeMode

@Immutable
data class FlowTokens(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccent: Color,
    val inkButtonBg: Color,
    val inkButtonFg: Color,
    val fallbackAccent: Color,
    val fallbackContainer: Color,
    val errorAccent: Color,
    val errorContainer: Color
)

private val DarkTokens = FlowTokens(
    isDark = true,
    bg = ObsidianBg,
    surface = ObsidianSurface,
    surfaceElevated = ObsidianSurfaceElevated,
    border = ObsidianBorder,
    textPrimary = ObsidianTextPrimary,
    textSecondary = ObsidianTextSecondary,
    textTertiary = ObsidianTextTertiary,
    accent = EmeraldSignal,
    accentContainer = EmeraldSignalDim,
    onAccent = OnEmeraldSignal,
    inkButtonBg = Color(0xFFFAFAFA),
    inkButtonFg = Color(0xFF09090B),
    fallbackAccent = AmberFallback,
    fallbackContainer = AmberFallbackDimDark,
    errorAccent = CrimsonErrorDark,
    errorContainer = CrimsonErrorDimDark
)

private val LightTokens = FlowTokens(
    isDark = false,
    bg = PorcelainBg,
    surface = PorcelainSurface,
    surfaceElevated = PorcelainSurfaceElevated,
    border = PorcelainBorder,
    textPrimary = PorcelainTextPrimary,
    textSecondary = PorcelainTextSecondary,
    textTertiary = PorcelainTextTertiary,
    accent = EmeraldInk,
    accentContainer = EmeraldInkDim,
    onAccent = Color.White,
    inkButtonBg = Color(0xFF0C0C0F),
    inkButtonFg = Color(0xFFFAFAFA),
    fallbackAccent = AmberFallback,
    fallbackContainer = AmberFallbackDimLight,
    errorAccent = CrimsonError,
    errorContainer = CrimsonErrorDimLight
)

val LocalFlowTokens = staticCompositionLocalOf { DarkTokens }

object FlowTheme {
    val tokens: FlowTokens
        @Composable
        get() = LocalFlowTokens.current
}

private val LightColors = lightColorScheme(
    primary = EmeraldInk,
    onPrimary = Color.White,
    primaryContainer = EmeraldInkDim,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = PorcelainTextPrimary,
    onSecondary = Color.White,
    background = PorcelainBg,
    onBackground = PorcelainTextPrimary,
    surface = PorcelainSurface,
    onSurface = PorcelainTextPrimary,
    surfaceVariant = PorcelainSurfaceElevated,
    onSurfaceVariant = PorcelainTextSecondary,
    outline = PorcelainBorder,
    error = CrimsonError,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = EmeraldSignal,
    onPrimary = OnEmeraldSignal,
    primaryContainer = EmeraldSignalDim,
    onPrimaryContainer = EmeraldSignal,
    secondary = ObsidianTextPrimary,
    onSecondary = ObsidianBg,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianBorder,
    error = CrimsonErrorDark,
    onError = Color(0xFF450A0A)
)

@Composable
fun HinglishFlowTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    adjustSystemBars: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val tokens = if (darkTheme) DarkTokens else LightTokens
    val colorScheme = if (darkTheme) DarkColors else LightColors

    if (adjustSystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFlowTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HinglishTypography,
            content = content
        )
    }
}
