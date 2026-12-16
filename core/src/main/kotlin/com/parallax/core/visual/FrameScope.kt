package com.parallax.core.visual

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Measurements for the Video Microscope, worked out from a decoded frame's ARGB pixels:
 * histograms, a luma waveform, colour samples, safe-area guides and the loupe's source square.
 * Luma here is Rec. 709 luma (Y') on the gamma-encoded values, as video scopes show it.
 */
object FrameScope {
    /** Share of the picture inside the action-safe and title-safe guides (SMPTE ST 2046-1). */
    const val ACTION_SAFE = 0.93f
    const val TITLE_SAFE = 0.90f

    class Histogram(val red: IntArray, val green: IntArray, val blue: IntArray, val luma: IntArray, val total: Int) {
        /** Share of pixels whose luma is at the very top (254 or 255). */
        val clippedHighlights: Float get() = if (total == 0) 0f else (luma[254] + luma[255]).toFloat() / total
        /** Share of pixels whose luma is at the very bottom (0 or 1). */
        val crushedShadows: Float get() = if (total == 0) 0f else (luma[0] + luma[1]).toFloat() / total
    }

    /** [counts] holds, for each column, how many pixels sit at each luma level (level 0 is black). */
    class Waveform(val columns: Int, val levels: Int, val counts: IntArray) {
        val max: Int = counts.maxOrNull() ?: 0
        fun count(column: Int, level: Int): Int = counts[column * levels + level]
    }

    data class Sample(val red: Int, val green: Int, val blue: Int, val x: Int, val y: Int, val pixels: Int) {
        val hex: String get() = "#%02X%02X%02X".format(red, green, blue)
        val luma: Int get() = luma8(red, green, blue)
        val lumaPercent: Int get() = (luma * 100f / 255f).roundToInt()

        /** Hue in degrees, saturation and value as 0 to 100. */
        val hsv: Triple<Int, Int, Int>
            get() {
                val r = red / 255f; val g = green / 255f; val b = blue / 255f
                val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                val d = mx - mn
                val h = when {
                    d == 0f -> 0f
                    mx == r -> 60f * (((g - b) / d) % 6f)
                    mx == g -> 60f * ((b - r) / d + 2f)
                    else -> 60f * ((r - g) / d + 4f)
                }.let { if (it < 0f) it + 360f else it }
                val s = if (mx == 0f) 0f else d / mx
                return Triple(h.roundToInt() % 360, (s * 100).roundToInt(), (mx * 100).roundToInt())
            }
    }

    /** A rectangle in frame pixels; right and bottom are exclusive. */
    data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /** A rectangle as fractions of the frame. */
    data class Fraction(val left: Float, val top: Float, val right: Float, val bottom: Float)

    fun luma8(r: Int, g: Int, b: Int): Int = (0.2126f * r + 0.7152f * g + 0.0722f * b).roundToInt().coerceIn(0, 255)

    fun luma8(argb: Int): Int = luma8((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    fun histogram(pixels: IntArray): Histogram {
        val r = IntArray(256); val g = IntArray(256); val b = IntArray(256); val y = IntArray(256)
        for (c in pixels) {
            val rr = (c shr 16) and 0xFF; val gg = (c shr 8) and 0xFF; val bb = c and 0xFF
            r[rr]++; g[gg]++; b[bb]++; y[luma8(rr, gg, bb)]++
        }
        return Histogram(r, g, b, y, pixels.size)
    }

    /** A luma waveform: the frame's width folded into [columns], luma folded into [levels]. */
    fun waveform(pixels: IntArray, width: Int, height: Int, columns: Int, levels: Int = 128): Waveform {
        require(width > 0 && height > 0 && pixels.size >= width * height) { "pixels don't match the size" }
        val cols = columns.coerceIn(1, width)
        val counts = IntArray(cols * levels)
        for (x in 0 until width) {
            val col = (x.toLong() * cols / width).toInt()
            val base = col * levels
            var i = x
            for (yy in 0 until height) {
                val level = luma8(pixels[i]) * levels / 256
                counts[base + level]++
                i += width
            }
        }
        return Waveform(cols, levels, counts)
    }

    /** The average colour of the square of side 2 × [radius] + 1 around ([x], [y]), kept inside the frame. */
    fun sample(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, radius: Int = 0): Sample? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val cx = x.coerceIn(0, width - 1); val cy = y.coerceIn(0, height - 1)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (yy in max(0, cy - radius)..min(height - 1, cy + radius)) {
            for (xx in max(0, cx - radius)..min(width - 1, cx + radius)) {
                val c = pixels[yy * width + xx]
                r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
            }
        }
        return Sample((r.toFloat() / n).roundToInt(), (g.toFloat() / n).roundToInt(), (b.toFloat() / n).roundToInt(), cx, cy, n)
    }

    /** A centred guide covering [fraction] of the width and height. */
    fun safeArea(fraction: Float): Fraction {
        val margin = (1f - fraction.coerceIn(0f, 1f)) / 2f
        return Fraction(margin, margin, 1f - margin, 1f - margin)
    }

    /**
     * The frame pixels a loupe shows: a [viewWidth] × [viewHeight] view at [zoom] screen pixels per
     * frame pixel, centred on ([centerX], [centerY]) and slid back inside the frame at the edges.
     */
    fun loupeSource(centerX: Int, centerY: Int, frameWidth: Int, frameHeight: Int, zoom: Float, viewWidth: Int, viewHeight: Int): PixelRect {
        val z = zoom.coerceAtLeast(1f)
        val w = (viewWidth / z).roundToInt().coerceIn(1, frameWidth)
        val h = (viewHeight / z).roundToInt().coerceIn(1, frameHeight)
        val left = (centerX - w / 2).coerceIn(0, frameWidth - w)
        val top = (centerY - h / 2).coerceIn(0, frameHeight - h)
        return PixelRect(left, top, left + w, top + h)
    }
}
