package com.parallax.core.timeline

import kotlin.math.roundToLong

/**
 * Zoom levels for the Time Microscope: a filmstrip that narrows from hours to minutes to seconds
 * to single frames around one point of a video.
 */
object TimeMicroscope {
    const val CELLS = 8
    private val SPANS = longArrayOf(3_600_000, 600_000, 60_000, 10_000, 1_000)

    /** Widest spans and below this one are fetched as exact frames rather than nearby keyframes. */
    const val EXACT_SPAN_MS = 10_000L

    /**
     * One zoom level. [frameStepMs] is set only for the single-frame level, which exists only when
     * the frame rate is known.
     */
    data class Level(val spanMs: Long, val frameStepMs: Double?, val exact: Boolean) {
        val isFrames get() = frameStepMs != null
    }

    /** Levels from widest (the whole video) to narrowest. */
    fun levels(durationMs: Long, frameRate: Float?): List<Level> {
        if (durationMs <= 0) return emptyList()
        val out = ArrayList<Level>()
        // Start with the whole video, then each standard span that is clearly shorter than it.
        out += Level(durationMs, null, durationMs <= EXACT_SPAN_MS)
        SPANS.filter { it * 3 <= durationMs * 2 }.forEach { out += Level(it, null, it <= EXACT_SPAN_MS) }
        val fps = frameRate?.takeIf { it in 1f..480f }
        if (fps != null) {
            val step = 1000.0 / fps
            val span = (step * CELLS).roundToLong()
            if (out.isEmpty() || span < out.last().spanMs) out += Level(span, step, exact = true)
        }
        return out
    }

    /** Timestamps for the filmstrip cells at [level], around [centerMs]. */
    fun cells(level: Level, centerMs: Long, durationMs: Long): List<Long> {
        if (durationMs <= 0) return emptyList()
        val last = durationMs - 1
        val step = level.frameStepMs
        if (step != null) {
            val centerFrame = (centerMs.coerceIn(0, last) / step).roundToLong()
            return (0 until CELLS).map { i -> ((centerFrame + i - CELLS / 2) * step).roundToLong() }
                .filter { it in 0..last }
                .distinct()
        }
        val w = window(level.spanMs, centerMs, durationMs)
        val len = w.last - w.first
        return (0 until CELLS).map { i -> (w.first + len * (2 * i + 1) / (2 * CELLS)).coerceIn(0, last) }.distinct()
    }

    /** The span-long window around [centerMs], kept inside the video. */
    fun window(spanMs: Long, centerMs: Long, durationMs: Long): LongRange {
        if (spanMs >= durationMs) return 0L..durationMs
        val start = (centerMs - spanMs / 2).coerceIn(0, durationMs - spanMs)
        return start..(start + spanMs)
    }

    /** Where the centre moves when stepping one window left (-1) or right (+1). */
    fun shift(level: Level, centerMs: Long, direction: Int, durationMs: Long): Long {
        val by = level.frameStepMs?.let { (it * CELLS).roundToLong() } ?: level.spanMs
        return (centerMs + direction * by).coerceIn(0, (durationMs - 1).coerceAtLeast(0))
    }

    /**
     * The frame a Living Thumbnail shows for a finger at [fraction] across it. Positions snap to
     * [steps] points so scrubbing back and forth reuses frames already decoded.
     */
    fun livingFrame(fraction: Float, durationMs: Long, steps: Int = 40): Long {
        if (durationMs <= 0) return 0
        val i = (fraction.coerceIn(0f, 1f) * steps).toInt().coerceAtMost(steps - 1)
        return (durationMs * (2L * i + 1) / (2L * steps)).coerceIn(0, durationMs - 1)
    }
}
