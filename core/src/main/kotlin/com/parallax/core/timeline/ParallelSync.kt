package com.parallax.core.timeline

import kotlin.math.abs

/**
 * Timing for Parallel Reality: the second video follows the first at a fixed offset. A positive
 * offset means the second video is ahead.
 */
object ParallelSync {
    /** Drift allowed before the second video is moved back into line. */
    const val TOLERANCE_MS = 120L

    /** Where the second video should be, or null when that point is outside it. */
    fun target(firstMs: Long, offsetMs: Long, secondDurationMs: Long?): Long? {
        val t = firstMs + offsetMs
        if (t < 0) return null
        if (secondDurationMs != null && secondDurationMs > 0 && t >= secondDurationMs) return null
        return t
    }

    /** True when the second video has drifted far enough from its target to move it. */
    fun needsResync(firstMs: Long, secondMs: Long, offsetMs: Long, secondDurationMs: Long?, toleranceMs: Long = TOLERANCE_MS): Boolean {
        val t = target(firstMs, offsetMs, secondDurationMs) ?: return false
        return abs(secondMs - t) > toleranceMs
    }

    /** The offset that keeps the two videos where they are now, used when relinking them. */
    fun offsetFrom(firstMs: Long, secondMs: Long): Long = secondMs - firstMs

    /** One frame's length in milliseconds, from the frame rate, or a 30 fps fallback. */
    fun frameMs(frameRate: Float?): Long {
        val fps = frameRate?.takeIf { it in 1f..480f } ?: 30f
        return (1000f / fps).toLong().coerceAtLeast(1)
    }
}
