package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val PocketServerDarkScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = ObsidianBg,
    primaryContainer = SignalOrangeDim,
    onPrimaryContainer = TextPrimary,
    secondary = PhosphorGreen,
    onSecondary = ObsidianBg,
    secondaryContainer = PhosphorGreenDim,
    onSecondaryContainer = TextPrimary,
    tertiary = AmberLed,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberLedDim,
    onTertiaryContainer = TextPrimary,
    error = CrimsonLed,
    onError = TextPrimary,
    errorContainer = CrimsonLedDim,
    onErrorContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    outline = CarbonBorder,
    outlineVariant = CarbonBorder
)

// Crisp micro-chamfered Swiss Brutalist geometry (no soft generic pill cards)
val PocketServerShapes = Shapes(
    extraSmall = RoundedCornerShape(1.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(3.dp),
    extraLarge = RoundedCornerShape(4.dp)
)

@Composable
fun PocketServerTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = PocketServerDarkScheme,
        typography = AppTypography,
        shapes = PocketServerShapes,
        content = content
    )
}
