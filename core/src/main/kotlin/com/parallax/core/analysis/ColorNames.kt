package com.parallax.core.analysis

import kotlin.math.max
import kotlin.math.min

enum class ColorName { RED, ORANGE, YELLOW, GREEN, CYAN, BLUE, PURPLE, PINK, DARK, BRIGHT, GRAY }

object ColorNames {
    /** HSV of an RGB color with components in 0..1. Hue in degrees. */
    fun hsv(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }.let { if (it < 0) it + 360f else it }
        val s = if (mx == 0f) 0f else d / mx
        return Triple(h, s, mx)
    }

    /** A plain name for the dominant look of a frame's average color. */
    fun classify(r: Float, g: Float, b: Float): ColorName {
        val (h, s, v) = hsv(r, g, b)
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        if (luma < 0.08f || v < 0.12f) return ColorName.DARK
        if (s < 0.22f) return if (luma > 0.8f) ColorName.BRIGHT else ColorName.GRAY
        return when {
            h < 15f || h >= 345f -> ColorName.RED
            h < 40f -> ColorName.ORANGE
            h < 70f -> ColorName.YELLOW
            h < 165f -> ColorName.GREEN
            h < 200f -> ColorName.CYAN
            h < 255f -> ColorName.BLUE
            h < 290f -> ColorName.PURPLE
            else -> ColorName.PINK
        }
    }
}
