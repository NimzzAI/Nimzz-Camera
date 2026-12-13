package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorOverlayDivider = HairlineTitanium.copy(alpha = 0.6f)

private val NimzzDarkColorScheme = darkColorScheme(
    primary = OpticalWhite,
    onPrimary = ObsidianBlack,
    primaryContainer = MachinedElevated,
    onPrimaryContainer = OpticalWhite,
    secondary = TelemetryAmber,
    onSecondary = ObsidianBlack,
    secondaryContainer = AnodizedSurface,
    onSecondaryContainer = TelemetryAmber,
    tertiary = LeicaCrimson,
    onTertiary = OpticalWhite,
    background = ObsidianBlack,
    onBackground = OpticalWhite,
    surface = MatteChassis,
    onSurface = OpticalWhite,
    surfaceVariant = AnodizedSurface,
    onSurfaceVariant = SilverEngraving,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MatteChassis,
    surfaceContainer = AnodizedSurface,
    surfaceContainerHigh = MachinedElevated,
    outline = HairlineTitanium,
    outlineVariant = ColorOverlayDivider,
    error = LeicaCrimson,
    onError = OpticalWhite
)

private val NimzzShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun NimzzCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NimzzDarkColorScheme,
        typography = NimzzTypography,
        shapes = NimzzShapes,
        content = content
    )
}
