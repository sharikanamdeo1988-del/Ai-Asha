package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorMixRaised = androidx.compose.ui.graphics.Color(0xFF282D3C)
private val ColorMixBorder = androidx.compose.ui.graphics.Color(0xFF1F2330)

private val CineForgeDarkScheme = darkColorScheme(
    primary = CyanPrism,
    onPrimary = ObsidianVoid,
    primaryContainer = CyanPrismContainer,
    onPrimaryContainer = CyanPrism,
    secondary = CinemaAmber,
    onSecondary = ObsidianVoid,
    secondaryContainer = CinemaAmberContainer,
    onSecondaryContainer = CinemaAmber,
    tertiary = PulseCoral,
    onTertiary = ObsidianVoid,
    tertiaryContainer = PulseCoralContainer,
    onTertiaryContainer = PulseCoral,
    background = ObsidianVoid,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = RaisedSurface,
    surfaceContainerHighest = ColorMixRaised,
    outline = HairlineBorder,
    outlineVariant = ColorMixBorder,
    error = PulseCoral,
    onError = ObsidianVoid,
    errorContainer = PulseCoralContainer,
    onErrorContainer = PulseCoral,
)

val CineForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CineForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CineForgeDarkScheme,
        typography = CineForgeTypography,
        shapes = CineForgeShapes,
        content = content,
    )
}
