package com.parallax.core.vision

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A greyscale picture with luma values 0..1, row by row. */
class GrayFrame(val width: Int, val height: Int, val pixels: FloatArray) {
    init { require(pixels.size >= width * height) { "too few pixels" } }

    operator fun get(x: Int, y: Int): Float = pixels[y * width + x]

    fun crop(x: Int, y: Int, w: Int, h: Int): GrayFrame {
        val out = FloatArray(w * h)
        for (yy in 0 until h) for (xx in 0 until w) out[yy * w + xx] = this[x + xx, y + yy]
        return GrayFrame(w, h, out)
    }

    companion object {
        fun fromArgb(argb: IntArray, width: Int, height: Int): GrayFrame =
            GrayFrame(width, height, FloatArray(width * height) { i ->
                val c = argb[i]
                (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f
            })
    }
}

/**
 * Follows a rectangular region from frame to frame by normalised cross-correlation: the template
 * is compared at every candidate position near the last one, and the best match wins. The score
 * (−1..1) doubles as the confidence. It follows position only; it doesn't resize the box.
 */
class RegionTracker(first: GrayFrame, x: Int, y: Int, val boxWidth: Int, val boxHeight: Int) {
    var x: Int = x; private set
    var y: Int = y; private set
    private var template: GrayFrame = first.crop(x, y, boxWidth, boxHeight)
    private val original: GrayFrame = template
    // Large boxes are sampled sparsely so each comparison costs about the same.
    private val stride: Int = max(1, ceil(sqrt(boxWidth * boxHeight / 1600.0)).toInt())

    data class Match(val x: Int, val y: Int, val score: Float)

    /** Finds the box in [frame], moves to it and returns where it is and how sure it is. */
    fun step(frame: GrayFrame, radius: Int = defaultRadius()): Match {
        val coarse = search(frame, template, x, y, radius, 2)
        val fine = search(frame, template, coarse.x, coarse.y, 2, 1)
        // If the adapted template has drifted, the original appearance may match better.
        val fromOriginal = search(frame, original, fine.x, fine.y, 2, 1)
        val best = if (fromOriginal.score > fine.score) fromOriginal else fine
        x = best.x; y = best.y
        if (best.score > ADAPT_ABOVE) template = blend(template, frame.crop(best.x, best.y, boxWidth, boxHeight), 0.2f)
        return best
    }

    /** Puts the box somewhere by hand (a correction) and learns its appearance there. */
    fun correct(frame: GrayFrame, newX: Int, newY: Int) {
        x = newX.coerceIn(0, frame.width - boxWidth)
        y = newY.coerceIn(0, frame.height - boxHeight)
        template = frame.crop(x, y, boxWidth, boxHeight)
    }

    fun defaultRadius(): Int = (max(boxWidth, boxHeight) / 2).coerceIn(12, 48)

    private fun search(frame: GrayFrame, t: GrayFrame, cx: Int, cy: Int, radius: Int, step: Int): Match {
        var best = Match(cx.coerceIn(0, frame.width - boxWidth), cy.coerceIn(0, frame.height - boxHeight), -2f)
        val minX = max(0, cx - radius); val maxX = min(frame.width - boxWidth, cx + radius)
        val minY = max(0, cy - radius); val maxY = min(frame.height - boxHeight, cy + radius)
        var yy = minY
        while (yy <= maxY) {
            var xx = minX
            while (xx <= maxX) {
                val s = ncc(frame, t, xx, yy, stride)
                if (s > best.score) best = Match(xx, yy, s)
                xx += step
            }
            yy += step
        }
        return best
    }

    companion object {
        const val ADAPT_ABOVE = 0.8f

        /** Normalised cross-correlation of [t] against [frame] with its top-left at ([x], [y]). */
        fun ncc(frame: GrayFrame, t: GrayFrame, x: Int, y: Int, stride: Int = 1): Float {
            var n = 0
            var sf = 0.0; var st = 0.0; var sff = 0.0; var stt = 0.0; var sft = 0.0
            var j = 0
            while (j < t.height) {
                var i = 0
                val fr = (y + j) * frame.width + x
                val tr = j * t.width
                while (i < t.width) {
                    val f = frame.pixels[fr + i].toDouble(); val v = t.pixels[tr + i].toDouble()
                    sf += f; st += v; sff += f * f; stt += v * v; sft += f * v; n++
                    i += stride
                }
                j += stride
            }
            if (n == 0) return 0f
            val cov = sft - sf * st / n
            val vf = sff - sf * sf / n
            val vt = stt - st * st / n
            if (vf <= 1e-9 || vt <= 1e-9) return 0f
            return (cov / sqrt(vf * vt)).toFloat()
        }

        private fun blend(a: GrayFrame, b: GrayFrame, amount: Float): GrayFrame =
            GrayFrame(a.width, a.height, FloatArray(a.pixels.size) { i -> a.pixels[i] * (1 - amount) + b.pixels[i] * amount })
    }
}

/** One tracked position: a box as fractions of the frame, with the tracker's confidence. */
data class FocusPoint(
    val timeMs: Long,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val confidence: Float,
    val manual: Boolean = false,
)

object FocusPath {
    /** Below this the user is asked to check the box. */
    const val LOW_CONFIDENCE = 0.6f

    /** The box at [timeMs], blended between the two nearest points; null outside the path. */
    fun at(points: List<FocusPoint>, timeMs: Long): FocusPoint? {
        if (points.isEmpty() || timeMs < points.first().timeMs || timeMs > points.last().timeMs) return null
        val i = points.indexOfLast { it.timeMs <= timeMs }
        val a = points[i]
        val b = points.getOrNull(i + 1) ?: return a
        if (b.timeMs == a.timeMs) return a
        val f = (timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs)
        fun lerp(p: Float, q: Float) = p + (q - p) * f
        return FocusPoint(
            timeMs, lerp(a.centerX, b.centerX), lerp(a.centerY, b.centerY), lerp(a.width, b.width), lerp(a.height, b.height),
            min(a.confidence, b.confidence),
        )
    }

    fun lowConfidence(points: List<FocusPoint>): List<FocusPoint> = points.filter { !it.manual && it.confidence < LOW_CONFIDENCE }

    /** Zoom and pan that put a box in the middle of a [viewWidth] × [viewHeight] picture without showing past its edges. */
    data class View(val zoom: Float, val translateX: Float, val translateY: Float)

    fun view(p: FocusPoint, viewWidth: Float, viewHeight: Float, maxZoom: Float = 4f): View {
        val zoom = min(1f / max(p.width, 0.01f), 1f / max(p.height, 0.01f)).coerceIn(1f, maxZoom)
        val limitX = (zoom - 1f) * viewWidth / 2f
        val limitY = (zoom - 1f) * viewHeight / 2f
        val tx = (-(p.centerX - 0.5f) * viewWidth * zoom).coerceIn(-limitX, limitX)
        val ty = (-(p.centerY - 0.5f) * viewHeight * zoom).coerceIn(-limitY, limitY)
        return View(zoom, tx, ty)
    }

    /** A box in tracker pixels as fractions of the frame. */
    fun point(timeMs: Long, x: Int, y: Int, w: Int, h: Int, frameWidth: Int, frameHeight: Int, confidence: Float, manual: Boolean = false) =
        FocusPoint(
            timeMs, (x + w / 2f) / frameWidth, (y + h / 2f) / frameHeight, w.toFloat() / frameWidth, h.toFloat() / frameHeight,
            confidence, manual,
        )

    fun toPixels(fraction: Float, size: Int): Int = (fraction * size).roundToInt()
}
