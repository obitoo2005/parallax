package com.parallax.core.timeline

/** A half-open span of media time in milliseconds. */
data class TimeRange(val startMs: Long, val endMs: Long) {
    init { require(endMs >= startMs) { "endMs < startMs" } }
    val lengthMs: Long get() = endMs - startMs
}

/**
 * The Ghost Timeline's memory: which parts of a video were actually watched. Ranges are kept
 * merged and sorted so storage stays small and rendering is a single pass.
 */
object WatchRanges {
    /** Gaps smaller than this are treated as continuous viewing. */
    const val MERGE_TOLERANCE_MS = 1_500L

    fun add(ranges: List<TimeRange>, range: TimeRange): List<TimeRange> {
        if (range.lengthMs <= 0) return ranges
        return merge(ranges + range)
    }

    fun merge(ranges: List<TimeRange>): List<TimeRange> {
        if (ranges.isEmpty()) return ranges
        val sorted = ranges.filter { it.lengthMs > 0 }.sortedBy { it.startMs }
        if (sorted.isEmpty()) return sorted
        val out = ArrayList<TimeRange>(sorted.size)
        var cur = sorted.first()
        for (r in sorted.drop(1)) {
            cur = if (r.startMs <= cur.endMs + MERGE_TOLERANCE_MS) {
                TimeRange(cur.startMs, maxOf(cur.endMs, r.endMs))
            } else {
                out += cur
                r
            }
        }
        out += cur
        return out
    }

    fun coveredMs(ranges: List<TimeRange>): Long = merge(ranges).sumOf { it.lengthMs }

    fun coverage(ranges: List<TimeRange>, durationMs: Long): Float =
        if (durationMs <= 0) 0f else (coveredMs(ranges).toFloat() / durationMs).coerceIn(0f, 1f)

    /** Parts of [0, durationMs) that were never watched: what a "skipped" layer shows. */
    fun gaps(ranges: List<TimeRange>, durationMs: Long): List<TimeRange> {
        val merged = merge(ranges)
        val out = mutableListOf<TimeRange>()
        var cursor = 0L
        for (r in merged) {
            if (r.startMs > cursor) out += TimeRange(cursor, minOf(r.startMs, durationMs))
            cursor = maxOf(cursor, r.endMs)
        }
        if (cursor < durationMs) out += TimeRange(cursor, durationMs)
        return out.filter { it.lengthMs > 0 }
    }

    /** Compact storage form: "0-1500;3000-9000". */
    fun encode(ranges: List<TimeRange>): String = merge(ranges).joinToString(";") { "${it.startMs}-${it.endMs}" }

    fun decode(s: String?): List<TimeRange> {
        if (s.isNullOrBlank()) return emptyList()
        return s.split(';').mapNotNull { part ->
            val a = part.substringBefore('-').toLongOrNull()
            val b = part.substringAfter('-', "").toLongOrNull()
            if (a != null && b != null && b >= a) TimeRange(a, b) else null
        }
    }
}

/**
 * Counts how often each part of a video was replayed. Positions are bucketed so the heat map
 * has a fixed size regardless of video length.
 */
object ReplayHeat {
    const val BUCKETS = 120

    fun bucketOf(positionMs: Long, durationMs: Long): Int =
        if (durationMs <= 0) 0 else ((positionMs.toDouble() / durationMs) * BUCKETS).toInt().coerceIn(0, BUCKETS - 1)

    /** Increment every bucket that [range] touches. */
    fun record(heat: IntArray, range: TimeRange, durationMs: Long): IntArray {
        require(heat.size == BUCKETS)
        if (durationMs <= 0 || range.lengthMs <= 0) return heat
        val out = heat.copyOf()
        for (b in bucketOf(range.startMs, durationMs)..bucketOf(range.endMs - 1, durationMs)) out[b]++
        return out
    }

    fun encode(heat: IntArray): String = heat.joinToString(",")
    fun decode(s: String?): IntArray {
        val parts = s?.split(',')?.mapNotNull { it.toIntOrNull() }
        return if (parts == null || parts.size != BUCKETS) IntArray(BUCKETS) else parts.toIntArray()
    }
}
