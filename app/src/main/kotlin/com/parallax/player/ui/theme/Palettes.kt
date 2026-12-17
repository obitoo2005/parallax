package com.parallax.player.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The app's colour schemes. Each one defines the few roles the design system uses; Material
 * colour roles are derived from them so stock components blend in.
 */
data class CinemaPalette(
    val key: String,
    val name: String,
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color = Color(0xFFE5484D),
    /** Bars and floating controls are drawn as frosted glass instead of solid fills. */
    val glass: Boolean = true,
    /** Tint laid over the blurred backdrop of glass surfaces. */
    val glassTint: Color,
)

object Palettes {
    /** The default: warm off-white with black text and black pills for what is selected. */
    val Light = CinemaPalette(
        key = "light", name = "Light", isLight = true,
        background = Color(0xFFF4F2EF), surface = Color(0xFFEBE8E4), surfaceRaised = Color(0xFFE1DED9),
        hairline = Color(0x14000000), textPrimary = Color(0xFF111111), textSecondary = Color(0xFF6B6864),
        accent = Color(0xFF111111), onAccent = Color(0xFFFFFFFF),
        glassTint = Color(0xFFFAF9F7),
    )
    val Dark = CinemaPalette(
        key = "dark", name = "Dark", isLight = false,
        background = Color(0xFF1C1C1E), surface = Color(0xFF2A2A2D), surfaceRaised = Color(0xFF38383B),
        hairline = Color(0x1FFFFFFF), textPrimary = Color(0xFFF5F5F7), textSecondary = Color(0xFF9A9AA0),
        accent = Color(0xFFF5F5F7), onAccent = Color(0xFF111111),
        glassTint = Color(0xFF2C2C2E),
    )
    val Amoled = CinemaPalette(
        key = "amoled", name = "AMOLED", isLight = false,
        background = Color(0xFF000000), surface = Color(0xFF121214), surfaceRaised = Color(0xFF1E1E21),
        hairline = Color(0x1FFFFFFF), textPrimary = Color(0xFFF5F5F7), textSecondary = Color(0xFF8E8E93),
        accent = Color(0xFFF5F5F7), onAccent = Color(0xFF000000),
        glassTint = Color(0xFF1C1C1E),
    )
    val Frost = CinemaPalette(
        key = "frost", name = "Frost", isLight = true,
        background = Color(0xFFEEF1F5), surface = Color(0xFFE2E7EE), surfaceRaised = Color(0xFFD6DDE6),
        hairline = Color(0x1A0A1A2F), textPrimary = Color(0xFF0E1621), textSecondary = Color(0xFF5B6675),
        accent = Color(0xFF0E1621), onAccent = Color(0xFFFFFFFF),
        glassTint = Color(0xFFF4F7FA),
    )

    /** The player is always dark, whatever the app's scheme, so the picture stands out. */
    val Player = Dark.copy(key = "player", background = Color(0xFF000000), glassTint = Color(0xFF3A3A3C))

    val all: List<CinemaPalette> = listOf(Light, Dark, Amoled, Frost)

    /** Unknown or retired keys fall back to the default. */
    fun byKey(key: String): CinemaPalette = all.firstOrNull { it.key == key } ?: Light

    /** For the command palette: spoken names to keys. */
    val spokenNames: Map<String, String> = all.associate { it.name.lowercase() to it.key } +
        mapOf(
            "default" to "light", "white" to "light", "day" to "light", "night" to "dark",
            "black" to "amoled", "oled" to "amoled", "glass" to "frost", "blue" to "frost",
        )
}
