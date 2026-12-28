package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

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

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun LiveStudioProTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
