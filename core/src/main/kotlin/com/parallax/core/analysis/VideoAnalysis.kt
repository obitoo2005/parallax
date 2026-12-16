package com.parallax.core.analysis

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One decoded frame, reduced to what the signature features need. Built on the device from a real
 * decoded frame; never estimated.
 *
 * @param grid 8×8 luma grid (row-major, 0..255) of the downscaled frame.
 */
class FrameSample(
    val timeMs: Long,
    val red: Float,
    val green: Float,
    val blue: Float,
    val grid: ByteArray,
) {
    init { require(grid.size == GRID_CELLS) { "grid must have $GRID_CELLS cells" } }

    /** Rec. 709 luma of the average color, 0..1. */
    val luma: Float get() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    fun gridAt(i: Int): Int = grid[i].toInt() and 0xFF

    /** 64-bit average hash: bit i is set when cell i is brighter than the frame's mean cell. */
    val hash: Long by lazy {
        var sum = 0
        for (i in 0 until GRID_CELLS) sum += gridAt(i)
        val mean = sum / GRID_CELLS.toFloat()
        var h = 0L
        for (i in 0 until GRID_CELLS) if (gridAt(i) > mean) h = h or (1L shl i)
        h
    }

    companion object {
        const val GRID_SIDE = 8
        const val GRID_CELLS = GRID_SIDE * GRID_SIDE
    }
}

/**
 * What Parallax measured about one video: frames sampled at a fixed interval and, when the video has
 * audio that could be decoded, the loudness of consecutive audio windows.
 */
class VideoAnalysis(
    val durationMs: Long,
    val frames: List<FrameSample>,
    val audioWindowMs: Long,
    /** Loudness per window in dBFS (-100..0), or null when there is no decodable audio. */
    val audioDb: FloatArray?,
) {
    val hasAudio: Boolean get() = audioDb != null && audioDb.isNotEmpty()
}

data class TimeSpan(val startMs: Long, val endMs: Long) {
    val lengthMs: Long get() = endMs - startMs
    operator fun contains(t: Long) = t in startMs until endMs
}

data class Scene(val index: Int, val startMs: Long, val endMs: Long, val keyFrameMs: Long) {
    val lengthMs: Long get() = endMs - startMs
}

/** A value in 0..1 at a point in time, used for timeline layers. */
data class LevelPoint(val timeMs: Long, val level: Float)

object Analysis {

    /** RMS of 16-bit PCM samples expressed in dBFS, clamped to [-100, 0]. */
    fun rmsDb(sumSquares: Double, count: Int): Float {
        if (count <= 0) return -100f
        val rms = sqrt(sumSquares / count) / 32768.0
        if (rms <= 1e-5) return -100f
        return (20 * log10(rms)).toFloat().coerceIn(-100f, 0f)
    }

    /** Mean absolute difference between two luma grids, 0..1. */
    fun gridDifference(a: FrameSample, b: FrameSample): Float {
        var d = 0
        for (i in 0 until FrameSample.GRID_CELLS) d += abs(a.gridAt(i) - b.gridAt(i))
        return d / (FrameSample.GRID_CELLS * 255f)
    }

    /** Motion intensity per sample: how much the picture changed since the previous sample. */
    fun motion(frames: List<FrameSample>): List<LevelPoint> {
        if (frames.isEmpty()) return emptyList()
        val out = ArrayList<LevelPoint>(frames.size)
        out += LevelPoint(frames[0].timeMs, 0f)
        for (i in 1 until frames.size) {
            // Scale so that a full cut reads near 1 and small motion is still visible.
            out += LevelPoint(frames[i].timeMs, min(1f, gridDifference(frames[i - 1], frames[i]) * 3f))
        }
        return out
    }

    fun brightness(frames: List<FrameSample>): List<LevelPoint> = frames.map { LevelPoint(it.timeMs, it.luma) }

    /**
     * Scene cuts: a sample starts a new scene when its change from the previous sample stands out from
     * the video's typical change (mean + [sensitivity] standard deviations) and clears an absolute floor.
     * Scenes shorter than [minSceneMs] are merged into the previous scene.
     */
    fun scenes(
        analysis: VideoAnalysis,
        sensitivity: Float = 2.5f,
        floor: Float = 0.12f,
        minSceneMs: Long = 1_500,
    ): List<Scene> {
        val frames = analysis.frames
        val end = max(analysis.durationMs, frames.lastOrNull()?.timeMs ?: 0L)
        if (frames.size < 2) return if (end > 0) listOf(Scene(0, 0, end, frames.firstOrNull()?.timeMs ?: 0)) else emptyList()
        val diffs = FloatArray(frames.size)
        for (i in 1 until frames.size) {
            // Combine structure change with average-color change so fades and color cuts both count.
            val a = frames[i - 1]; val b = frames[i]
            val color = (abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)) / 3f
            diffs[i] = gridDifference(a, b) * 0.75f + color * 0.25f
        }
        val tail = diffs.drop(1)
        val mean = tail.average().toFloat()
        val sd = sqrt(tail.map { (it - mean) * (it - mean) }.average()).toFloat()
        val threshold = max(floor, mean + sensitivity * sd)
        val starts = mutableListOf(0L)
        for (i in 1 until frames.size) {
            if (diffs[i] >= threshold) {
                val t = frames[i].timeMs
                if (t - starts.last() >= minSceneMs) starts += t
            }
        }
        return starts.mapIndexed { i, s ->
            val e = if (i + 1 < starts.size) starts[i + 1] else end
            val key = frames.firstOrNull { it.timeMs >= s + min(500L, (e - s) / 3) && it.timeMs < e }?.timeMs ?: s
            Scene(i, s, e, key)
        }.filter { it.lengthMs > 0 }
    }

    /** Stretches where the audio stays below [thresholdDb] for at least [minMs]. Empty when there is no audio. */
    fun silences(analysis: VideoAnalysis, thresholdDb: Float = -45f, minMs: Long = 1_500): List<TimeSpan> {
        val db = analysis.audioDb ?: return emptyList()
        val w = analysis.audioWindowMs
        val out = mutableListOf<TimeSpan>()
        var start = -1
        for (i in 0..db.size) {
            val quiet = i < db.size && db[i] < thresholdDb
            if (quiet && start < 0) start = i
            if (!quiet && start >= 0) {
                val span = TimeSpan(start * w, min(i * w, analysis.durationMs.takeIf { it > 0 } ?: (i * w)))
                if (span.lengthMs >= minMs) out += span
                start = -1
            }
        }
        return out
    }

    /** Audio activity normalised to 0..1 (-60 dBFS and below reads 0). */
    fun audioActivity(analysis: VideoAnalysis): List<LevelPoint> {
        val db = analysis.audioDb ?: return emptyList()
        return db.mapIndexed { i, v -> LevelPoint(i * analysis.audioWindowMs, ((v + 60f) / 60f).coerceIn(0f, 1f)) }
    }

    /** The [count] loudest moments, each at least [spacingMs] apart, loudest first. */
    fun loudest(analysis: VideoAnalysis, count: Int = 5, spacingMs: Long = 5_000): List<Pair<Long, Float>> {
        val db = analysis.audioDb ?: return emptyList()
        val order = db.indices.sortedByDescending { db[it] }
        val picked = mutableListOf<Pair<Long, Float>>()
        for (i in order) {
            if (db[i] <= -60f) break
            val t = i * analysis.audioWindowMs
            if (picked.none { abs(it.first - t) < spacingMs }) picked += t to db[i]
            if (picked.size == count) break
        }
        return picked
    }

    /** Stretches whose average color is classed as [color], merged across neighbouring samples. */
    fun colorSpans(analysis: VideoAnalysis, color: ColorName, minMs: Long = 1_000): List<TimeSpan> {
        val frames = analysis.frames
        if (frames.isEmpty()) return emptyList()
        val step = if (frames.size > 1) frames[1].timeMs - frames[0].timeMs else analysis.durationMs
        val out = mutableListOf<TimeSpan>()
        var start: Long? = null
        for ((i, f) in frames.withIndex()) {
            val match = ColorNames.classify(f.red, f.green, f.blue) == color
            if (match && start == null) start = f.timeMs
            val last = i == frames.lastIndex
            if (start != null && (!match || last)) {
                val end = if (match) min(f.timeMs + step, analysis.durationMs.coerceAtLeast(f.timeMs)) else f.timeMs
                if (end - start >= minMs) out += TimeSpan(start, end)
                start = null
            }
        }
        return out
    }
}
