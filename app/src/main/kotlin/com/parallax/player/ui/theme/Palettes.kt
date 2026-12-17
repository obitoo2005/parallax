package com.parallax.player.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Last Player palettes. Each one defines the few roles the design system uses; Material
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
    val glass: Boolean = false,
)

object Palettes {
    val Light = CinemaPalette(
        key = "light", name = "Light", isLight = true,
        background = Color(0xFFFAF6F3), surface = Color(0xFFF5F0ED), surfaceRaised = Color(0xFFF0EBE8),
        hairline = Color(0x180C0B0B), textPrimary = Color(0xFF0C0B0B), textSecondary = Color(0xFF534F4E),
        accent = Color(0xFF0A0909), onAccent = Color.White, danger = Color(0xFFC22630),
    )
    // The previous default's persisted key now opens the new neutral Dark appearance.
    val LiquidGlass = CinemaPalette(
        key = "glass", name = "Dark", isLight = false,
        background = Color(0xFF131314), surface = Color(0xFF1F1F20), surfaceRaised = Color(0xFF29292A),
        hairline = Color(0x24FFFFFF), textPrimary = Color(0xFFFCFAF8), textSecondary = Color(0xFFBDBAB8),
        accent = Color.White, onAccent = Color(0xFF101010), danger = Color(0xFFFF777D), glass = true,
    )
    val Amoled = CinemaPalette(
        key = "amoled", name = "AMOLED", isLight = false,
        background = Color.Black, surface = Color(0xFF0C0C0C), surfaceRaised = Color(0xFF171717),
        hairline = Color(0x20FFFFFF), textPrimary = Color.White, textSecondary = Color(0xFFAEAEAE),
        accent = Color.White, onAccent = Color.Black, danger = Color(0xFFFF777D),
    )
    val Obsidian = CinemaPalette(
        key = "obsidian", name = "Obsidian", isLight = false,
        background = Color(0xFF0D0E10), surface = Color(0xFF15171A), surfaceRaised = Color(0xFF1E2125),
        hairline = Color(0x24FFFFFF), textPrimary = Color(0xFFE9EAEC), textSecondary = Color(0xFF8B9098),
        accent = Color(0xFF9FB4C7), onAccent = Color(0xFF0B1118),
    )
    val MidnightBlue = CinemaPalette(
        key = "midnight", name = "Midnight Blue", isLight = false,
        background = Color(0xFF050A16), surface = Color(0xFF0B1426), surfaceRaised = Color(0xFF132039),
        hairline = Color(0x263D6BFF), textPrimary = Color(0xFFE4EBFF), textSecondary = Color(0xFF8292B8),
        accent = Color(0xFF6F9BFF), onAccent = Color(0xFF020818),
    )
    val Frost = CinemaPalette(
        key = "frost", name = "Frost", isLight = true,
        background = Color(0xFFF3F5F8), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFE9EDF2),
        hairline = Color(0x1F0A1A2F), textPrimary = Color(0xFF0E1621), textSecondary = Color(0xFF5B6675),
        accent = Color(0xFF131A22), onAccent = Color.White, danger = Color(0xFFC22630),
    )
    val CinemaRed = CinemaPalette(
        key = "cinema_red", name = "Cinema Red", isLight = false,
        background = Color(0xFF080404), surface = Color(0xFF130909), surfaceRaised = Color(0xFF1F0F0F),
        hairline = Color(0x26FF5A4F), textPrimary = Color(0xFFF6E9E7), textSecondary = Color(0xFFA08480),
        accent = Color(0xFFE0483E), onAccent = Color(0xFFFFFFFF),
    )
    val Monochrome = CinemaPalette(
        key = "monochrome", name = "Monochrome", isLight = false,
        background = Color(0xFF000000), surface = Color(0xFF0E0E0E), surfaceRaised = Color(0xFF1A1A1A),
        hairline = Color(0x26FFFFFF), textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFF8C8C8C),
        accent = Color(0xFFFFFFFF), onAccent = Color(0xFF000000),
    )
    val RetroFilm = CinemaPalette(
        key = "retro_film", name = "Retro Film", isLight = false,
        background = Color(0xFF14110C), surface = Color(0xFF1E1A13), surfaceRaised = Color(0xFF2A241A),
        hairline = Color(0x2EE8D3A8), textPrimary = Color(0xFFEDE0C4), textSecondary = Color(0xFFA6977A),
        accent = Color(0xFFD99A3E), onAccent = Color(0xFF1A1004),
    )
    val Cyberpunk = CinemaPalette(
        key = "cyberpunk", name = "Cyberpunk", isLight = false,
        background = Color(0xFF07050D), surface = Color(0xFF110D1C), surfaceRaised = Color(0xFF1B1530),
        hairline = Color(0x33F2E14C), textPrimary = Color(0xFFEDE9FF), textSecondary = Color(0xFF8F86B3),
        accent = Color(0xFFF2E14C), onAccent = Color(0xFF110D1C),
    )
    val WarmPaper = CinemaPalette(
        key = "warm_paper", name = "Warm Paper", isLight = true,
        background = Color(0xFFF4EFE6), surface = Color(0xFFFBF8F2), surfaceRaised = Color(0xFFEAE3D6),
        hairline = Color(0x261F1A12), textPrimary = Color(0xFF1F1A12), textSecondary = Color(0xFF6E6555),
        accent = Color(0xFF9A5B2B), onAccent = Color(0xFFFFFFFF),
    )

    val appearances = listOf(Light, LiquidGlass, Amoled, Frost)
    val all = appearances + listOf(Obsidian, MidnightBlue, CinemaRed, Monochrome, RetroFilm, Cyberpunk, WarmPaper)

    fun byKey(key: String): CinemaPalette = all.firstOrNull { it.key == key } ?: Light

    /** For the command palette: spoken names to keys. */
    val spokenNames: Map<String, String> = all.associate { it.name.lowercase() to it.key } +
        mapOf("glass" to "glass", "liquid glass" to "glass", "default" to "light", "amoled" to "amoled", "black" to "amoled", "dark" to "glass", "light" to "light", "paper" to "warm_paper",
            "red" to "cinema_red", "blue" to "midnight", "mono" to "monochrome", "retro" to "retro_film")
}
