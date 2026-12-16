package com.parallax.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import android.os.Build
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalPalette = staticCompositionLocalOf { Palettes.LiquidGlass }
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Numbers in the HUD use a monospaced face so timecodes don't jitter as they change. */
val HudNumerals = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.4.sp)

private val CinemaTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Light, fontSize = 32.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 19.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 0.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 1.2.sp),
)

@Composable
fun ParallaxTheme(base: CinemaPalette, reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    val palette = withDeviceAccent(base)
    val scheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.background, onBackground = palette.textPrimary,
            surface = palette.surface, onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceRaised,
            surfaceContainerHighest = palette.surfaceRaised, surfaceContainerLow = palette.surface,
            outline = palette.hairline, outlineVariant = palette.hairline, error = palette.danger,
            secondaryContainer = palette.accent.copy(alpha = 0.18f), onSecondaryContainer = palette.textPrimary,
        )
    } else {
        darkColorScheme(
            primary = palette.accent, onPrimary = palette.onAccent,
            secondary = palette.accent, onSecondary = palette.onAccent,
            background = palette.background, onBackground = palette.textPrimary,
            surface = palette.surface, onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceRaised, onSurfaceVariant = palette.textSecondary,
            surfaceContainer = palette.surface, surfaceContainerHigh = palette.surfaceRaised,
            surfaceContainerHighest = palette.surfaceRaised, surfaceContainerLow = palette.background,
            surfaceContainerLowest = palette.background,
            outline = palette.hairline, outlineVariant = palette.hairline, error = palette.danger,
            secondaryContainer = palette.accent.copy(alpha = 0.16f), onSecondaryContainer = palette.textPrimary,
        )
    }
    CompositionLocalProvider(LocalPalette provides palette, LocalReduceMotion provides reduceMotion) {
        MaterialTheme(colorScheme = scheme, typography = CinemaTypography, content = content)
    }
}

/** Swaps in the phone's own accent colour (Android 12+) for palettes that ask for it. */
@Composable
private fun withDeviceAccent(palette: CinemaPalette): CinemaPalette {
    if (!palette.dynamicAccent || Build.VERSION.SDK_INT < 31) return palette
    val context = LocalContext.current
    return remember(palette, context) {
        val scheme = if (palette.isLight) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
        palette.copy(accent = scheme.primary, onAccent = scheme.onPrimary)
    }
}
