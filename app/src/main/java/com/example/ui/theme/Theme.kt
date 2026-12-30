package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AirMediaDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = OnCyan,
    primaryContainer = CyanDeep,
    onPrimaryContainer = CyanBright,
    secondary = EmeraldLive,
    onSecondary = OnCyan,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldLive,
    tertiary = AmberWarn,
    onTertiary = OnCyan,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarn,
    error = CoralError,
    onError = TextPrimary,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle
)

val AirMediaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AirMediaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AirMediaDarkColorScheme,
        typography = AppTypography,
        shapes = AirMediaShapes,
        content = content
    )
}
