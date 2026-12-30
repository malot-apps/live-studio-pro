package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode

/**
 * Semantic broadcast palette providing consistent, high-contrast tokens across
 * both Dark (Obsidian Broadcast) and Light (Daylight Control Room) modes.
 */
@Immutable
data class StudioPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentDim: Color,
    val onAccent: Color,
    val live: Color,
    val liveDim: Color,
    val onLive: Color,
    val ok: Color,
    val okDim: Color,
    val warn: Color,
    val warnDim: Color,
)

val DarkStudioPalette = StudioPalette(
    isDark = true,
    bg = ObsidianBg,
    surface = ConsoleSurface,
    surfaceHigh = ConsoleSurfaceHigh,
    surfaceHighest = ConsoleSurfaceHighest,
    border = ConsoleBorder,
    borderStrong = ConsoleBorderStrong,
    textPrimary = StudioTextPrimary,
    textSecondary = StudioTextSecondary,
    textMuted = StudioTextMuted,
    accent = SignalCyan,
    accentDim = SignalCyanDim,
    onAccent = StudioOnCyan,
    live = TallyLive,
    liveDim = TallyLiveDim,
    onLive = StudioOnLive,
    ok = SignalEmerald,
    okDim = SignalEmeraldDim,
    warn = SignalAmber,
    warnDim = SignalAmberDim,
)

val LightStudioPalette = StudioPalette(
    isDark = false,
    bg = LightStudioBg,
    surface = LightConsoleSurface,
    surfaceHigh = LightConsoleSurfaceHigh,
    surfaceHighest = LightConsoleSurfaceHighest,
    border = LightConsoleBorder,
    borderStrong = LightConsoleBorderStrong,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    accent = LightSignalCyan,
    accentDim = LightSignalCyanDim,
    onAccent = Color.White,
    live = LightTallyLive,
    liveDim = LightTallyLiveDim,
    onLive = Color.White,
    ok = LightSignalEmerald,
    okDim = LightSignalEmeraldDim,
    warn = LightSignalAmber,
    warnDim = LightSignalAmberDim,
)

val LocalStudioPalette = staticCompositionLocalOf { DarkStudioPalette }

private val StudioDarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = StudioOnCyan,
    primaryContainer = SignalCyanDim,
    onPrimaryContainer = SignalCyanBright,
    secondary = SignalViolet,
    onSecondary = StudioTextPrimary,
    secondaryContainer = ConsoleSurfaceHighest,
    onSecondaryContainer = StudioTextPrimary,
    tertiary = SignalAmber,
    onTertiary = ObsidianBg,
    tertiaryContainer = SignalAmberDim,
    onTertiaryContainer = SignalAmber,
    error = TallyLive,
    onError = StudioOnLive,
    errorContainer = TallyLiveDim,
    onErrorContainer = TallyLive,
    background = ObsidianBg,
    onBackground = StudioTextPrimary,
    surface = ConsoleSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = ConsoleSurfaceHigh,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ConsoleSurface,
    surfaceContainer = ConsoleSurfaceHigh,
    surfaceContainerHigh = ConsoleSurfaceHighest,
    surfaceContainerHighest = ConsoleBorder,
    outline = ConsoleBorder,
    outlineVariant = ConsoleBorderStrong,
)

private val StudioLightColorScheme = lightColorScheme(
    primary = LightSignalCyan,
    onPrimary = Color.White,
    primaryContainer = LightSignalCyanDim,
    onPrimaryContainer = Color(0xFF00405A),
    secondary = SignalViolet,
    onSecondary = Color.White,
    secondaryContainer = LightConsoleSurfaceHighest,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightSignalAmber,
    onTertiary = Color.White,
    tertiaryContainer = LightSignalAmberDim,
    onTertiaryContainer = Color(0xFF663D00),
    error = LightTallyLive,
    onError = Color.White,
    errorContainer = LightTallyLiveDim,
    onErrorContainer = LightTallyLive,
    background = LightStudioBg,
    onBackground = LightTextPrimary,
    surface = LightConsoleSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightConsoleSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightStudioBg,
    surfaceContainer = LightConsoleSurfaceHigh,
    surfaceContainerHigh = LightConsoleSurfaceHighest,
    surfaceContainerHighest = LightConsoleBorder,
    outline = LightConsoleBorder,
    outlineVariant = LightConsoleBorderStrong,
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LiveStudioProTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accentPreset: com.example.model.StudioAccentPreset = com.example.model.StudioAccentPreset.OBSIDIAN_CYAN,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val basePalette = if (useDark) DarkStudioPalette else LightStudioPalette
    val (accentColor, accentDimColor, onAccentColor) = when (accentPreset) {
        com.example.model.StudioAccentPreset.OBSIDIAN_CYAN -> Triple(
            basePalette.accent,
            basePalette.accentDim,
            basePalette.onAccent,
        )
        com.example.model.StudioAccentPreset.CRIMSON_STUDIO -> if (useDark) {
            Triple(Color(0xFFFF5C6C), Color(0xFF42151C), Color(0xFF1A0407))
        } else {
            Triple(Color(0xFFC81E3A), Color(0xFFFDE8EC), Color.White)
        }
        com.example.model.StudioAccentPreset.EMERALD_BROADCAST -> if (useDark) {
            Triple(Color(0xFF1FE095), Color(0xFF0C3827), Color(0xFF041A12))
        } else {
            Triple(Color(0xFF0A8558), Color(0xFFDFF7EE), Color.White)
        }
        com.example.model.StudioAccentPreset.VIOLET_DECK -> if (useDark) {
            Triple(Color(0xFFA292FF), Color(0xFF282154), Color(0xFF0C091F))
        } else {
            Triple(Color(0xFF5B46D9), Color(0xFFECE9FD), Color.White)
        }
    }
    val palette = basePalette.copy(
        accent = accentColor,
        accentDim = accentDimColor,
        onAccent = onAccentColor,
    )
    val baseScheme = if (useDark) StudioDarkColorScheme else StudioLightColorScheme
    val colorScheme = baseScheme.copy(
        primary = accentColor,
        onPrimary = onAccentColor,
        primaryContainer = accentDimColor,
        onPrimaryContainer = if (useDark) accentColor else palette.textPrimary,
    )

    CompositionLocalProvider(LocalStudioPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content,
        )
    }
}

object StudioTheme {
    val palette: StudioPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalStudioPalette.current
}
