package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ShieldRadarDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = VoidNavy,
    primaryContainer = NeonCyanContainer,
    onPrimaryContainer = NeonCyan,
    secondary = EmeraldSignal,
    onSecondary = VoidNavy,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldSignal,
    tertiary = AmberWarning,
    onTertiary = VoidNavy,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    error = CoralError,
    onError = VoidNavy,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError,
    background = VoidNavy,
    onBackground = TextPrimary,
    surface = PanelSlate,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidNavy,
    surfaceContainerLow = PanelSlate,
    surfaceContainer = ElevatedCard,
    surfaceContainerHigh = ElevatedCardHigh,
    outline = GridHairline,
    outlineVariant = SubtleBorder
)

val ShieldRadarShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ShieldRadarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShieldRadarDarkColorScheme,
        typography = ShieldRadarTypography,
        shapes = ShieldRadarShapes,
        content = content
    )
}
