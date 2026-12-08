package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val NetPulseDarkColorScheme = darkColorScheme(
    primary = NeonGreen,
    onPrimary = ObsidianBg,
    primaryContainer = NeonGreenDim.copy(alpha = 0.18f),
    onPrimaryContainer = NeonGreen,
    secondary = ElectricBlue,
    onSecondary = ObsidianBg,
    secondaryContainer = ElectricBlueDim.copy(alpha = 0.18f),
    onSecondaryContainer = ElectricBlue,
    tertiary = AmberWarning,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalCard,
    surfaceContainerHigh = CharcoalElevated,
    outline = CyberBorder,
    outlineVariant = CyberBorder.copy(alpha = 0.5f),
    error = CrimsonAlert,
    onError = ObsidianBg,
    errorContainer = CrimsonAlert.copy(alpha = 0.18f),
    onErrorContainer = CrimsonAlert
)

val NetPulseShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun NetPulseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NetPulseDarkColorScheme,
        typography = NetPulseTypography,
        shapes = NetPulseShapes,
        content = content
    )
}
