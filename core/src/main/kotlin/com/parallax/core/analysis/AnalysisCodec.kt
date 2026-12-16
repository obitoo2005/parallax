package com.parallax.core.analysis

import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Compact binary form of a [VideoAnalysis] for storage (about 70 bytes per sampled frame). */
object AnalysisCodec {
    private const val VERSION: Byte = 1

    fun encode(a: VideoAnalysis): ByteArray {
        val audio = a.audioDb
        val size = 1 + 8 + 4 + a.frames.size * (4 + 3 + FrameSample.GRID_CELLS) + 8 + 4 + (audio?.size ?: 0)
        val buf = ByteBuffer.allocate(size)
        buf.put(VERSION)
        buf.putLong(a.durationMs)
        buf.putInt(a.frames.size)
        for (f in a.frames) {
            buf.putInt(f.timeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            buf.put(unit(f.red)); buf.put(unit(f.green)); buf.put(unit(f.blue))
            buf.put(f.grid)
        }
        buf.putLong(a.audioWindowMs)
        buf.putInt(audio?.size ?: -1)
        audio?.forEach { buf.put((-it * 2f).roundToInt().coerceIn(0, 200).toByte()) }
        return buf.array().copyOf(buf.position())
    }

    fun decode(bytes: ByteArray): VideoAnalysis? = runCatching {
        val buf = ByteBuffer.wrap(bytes)
        if (buf.get() != VERSION) return null
        val duration = buf.getLong()
        val n = buf.getInt()
        val frames = ArrayList<FrameSample>(n)
        repeat(n) {
            val t = buf.getInt().toLong()
            val r = (buf.get().toInt() and 0xFF) / 255f
            val g = (buf.get().toInt() and 0xFF) / 255f
            val b = (buf.get().toInt() and 0xFF) / 255f
            val grid = ByteArray(FrameSample.GRID_CELLS).also { buf.get(it) }
            frames += FrameSample(t, r, g, b, grid)
        }
        val window = buf.getLong()
        val count = buf.getInt()
        val audio = if (count < 0) null else FloatArray(count) { -((buf.get().toInt() and 0xFF) / 2f) }
        VideoAnalysis(duration, frames, window, audio)
    }.getOrNull()

    private fun unit(v: Float): Byte = (v * 255f).roundToInt().coerceIn(0, 255).toByte()
}
