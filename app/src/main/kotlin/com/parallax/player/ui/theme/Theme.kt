package com.parallax.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalPalette = staticCompositionLocalOf { Palettes.Light }
val LocalReduceMotion = staticCompositionLocalOf { false }

// Proportional labels, tabular digits: progress counters never shift horizontally.
val HudNumerals = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum",
    fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp,
)

private fun type(size: Int, height: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontSize = size.sp, lineHeight = height.sp,
    fontWeight = weight, letterSpacing = tracking.sp,
)

private val CinemaTypography = Typography(
    displaySmall = type(32, 38, FontWeight.ExtraBold, -1.15f),
    headlineSmall = type(24, 30, FontWeight.Bold, -0.75f),
    titleLarge = type(20, 25, FontWeight.Bold, -0.55f),
    titleMedium = type(17, 22, FontWeight.Bold, -0.4f),
    titleSmall = type(15, 20, FontWeight.Bold, -0.25f),
    bodyLarge = type(15, 21, FontWeight.Normal, -0.1f),
    bodyMedium = type(14, 19, FontWeight.Normal, -0.1f),
    bodySmall = type(12, 17, FontWeight.Normal),
    labelLarge = type(14, 18, FontWeight.SemiBold, -0.2f),
    labelMedium = type(12, 16, FontWeight.Medium, -0.1f),
    labelSmall = type(10, 14, FontWeight.SemiBold, 0.2f),
)

@Composable
fun ParallaxTheme(base: CinemaPalette, reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    val palette = base
    val scheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.surfaceRaised, onPrimaryContainer = palette.textPrimary,
            tertiary = palette.accent, onTertiary = palette.onAccent,
            inverseSurface = palette.textPrimary, inverseOnSurface = palette.background,
            inversePrimary = palette.onAccent, surfaceTint = palette.surface,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.background, onBackground = palette.textPrimary,
            surface = palette.surface, onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceRaised,
            surfaceContainerHighest = palette.surfaceRaised, surfaceContainerLow = palette.surface,
            outline = palette.textSecondary, outlineVariant = palette.hairline, error = palette.danger,
            secondaryContainer = palette.accent, onSecondaryContainer = palette.onAccent,
        )
    } else {
        darkColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            primaryContainer = palette.surfaceRaised, onPrimaryContainer = palette.textPrimary,
            tertiary = palette.accent, onTertiary = palette.onAccent,
            inverseSurface = palette.textPrimary, inverseOnSurface = palette.background,
            inversePrimary = palette.onAccent, surfaceTint = palette.surface,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.background, onBackground = palette.textPrimary,
            surface = palette.surface, onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceRaised,
            surfaceContainerHighest = palette.surfaceRaised, surfaceContainerLow = palette.background,
            surfaceContainerLowest = palette.background,
            outline = palette.textSecondary, outlineVariant = palette.hairline, error = palette.danger,
            secondaryContainer = palette.accent, onSecondaryContainer = palette.onAccent,
        )
    }
    CompositionLocalProvider(LocalPalette provides palette, LocalReduceMotion provides reduceMotion) {
        MaterialTheme(colorScheme = scheme, typography = CinemaTypography, content = content)
    }
}
