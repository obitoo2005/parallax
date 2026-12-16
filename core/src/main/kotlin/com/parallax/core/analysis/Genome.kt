package com.parallax.core.analysis

import kotlin.math.abs
import kotlin.math.sqrt

/** One cell of a Video Genome strip, covering an equal share of the video. */
data class GenomeCell(
    val red: Float,
    val green: Float,
    val blue: Float,
    /** Motion 0..1 within the cell. */
    val motion: Float,
    /** Audio activity 0..1 within the cell, or null when there is no audio. */
    val audio: Float?,
    /** True when a scene starts inside this cell. */
    val sceneStart: Boolean,
)

/**
 * The Video Genome: a fixed-length strip built from measured colors, motion, scene distribution and
 * audio, plus a duration-independent descriptor used for similarity.
 */
data class Genome(val cells: List<GenomeCell>, val descriptor: FloatArray) {
    companion object {
        const val CELLS = 48
        // Descriptor layout: 12 hue bins + gray + dark + bright (color share), motion mean, motion sd,
        // scene rate, audio mean, silence share.
        const val DESCRIPTOR_SIZE = 20
    }
}

object GenomeBuilder {

    fun build(analysis: VideoAnalysis, cellCount: Int = Genome.CELLS): Genome? {
        val frames = analysis.frames
        if (frames.isEmpty() || analysis.durationMs <= 0) return null
        val motion = Analysis.motion(frames)
        val audio = Analysis.audioActivity(analysis)
        val scenes = Analysis.scenes(analysis)
        val span = analysis.durationMs.toDouble() / cellCount
        val cells = (0 until cellCount).map { c ->
            val from = (c * span).toLong(); val to = ((c + 1) * span).toLong()
            val fs = frames.filter { it.timeMs in from until to }.ifEmpty { listOf(frames.minBy { abs(it.timeMs - (from + to) / 2) }) }
            val ms = motion.filter { it.timeMs in from until to }
            val au = audio.filter { it.timeMs in from until to }
            GenomeCell(
                red = fs.map { it.red }.average().toFloat(),
                green = fs.map { it.green }.average().toFloat(),
                blue = fs.map { it.blue }.average().toFloat(),
                motion = if (ms.isEmpty()) 0f else ms.maxOf { it.level },
                audio = if (!analysis.hasAudio) null else if (au.isEmpty()) 0f else au.map { it.level }.average().toFloat(),
                sceneStart = scenes.any { it.index > 0 && it.startMs in from until to },
            )
        }
        return Genome(cells, descriptor(analysis, motion, scenes))
    }

    private fun descriptor(analysis: VideoAnalysis, motion: List<LevelPoint>, scenes: List<Scene>): FloatArray {
        val d = FloatArray(Genome.DESCRIPTOR_SIZE)
        val frames = analysis.frames
        for (f in frames) {
            val bin = when (ColorNames.classify(f.red, f.green, f.blue)) {
                ColorName.GRAY -> 12
                ColorName.DARK -> 13
                ColorName.BRIGHT -> 14
                else -> (ColorNames.hsv(f.red, f.green, f.blue).first / 30f).toInt().coerceIn(0, 11)
            }
            d[bin] += 1f / frames.size
        }
        val m = motion.map { it.level }
        val mean = if (m.isEmpty()) 0f else m.average().toFloat()
        d[15] = mean
        d[16] = if (m.isEmpty()) 0f else sqrt(m.map { (it - mean) * (it - mean) }.average()).toFloat()
        // Scenes per minute, squashed into 0..1.
        val perMinute = scenes.size / (analysis.durationMs / 60_000f).coerceAtLeast(1f / 60f)
        d[17] = (perMinute / 30f).coerceIn(0f, 1f)
        val audio = Analysis.audioActivity(analysis).map { it.level }
        d[18] = if (audio.isEmpty()) 0f else audio.average().toFloat()
        val silent = Analysis.silences(analysis).sumOf { it.lengthMs }
        d[19] = if (!analysis.hasAudio) 0f else (silent.toFloat() / analysis.durationMs).coerceIn(0f, 1f)
        return d
    }

    /** Cosine similarity of two descriptors, 0..1. An estimate, not an identity claim. */
    fun similarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat().coerceIn(0f, 1f)
    }

    fun encodeDescriptor(d: FloatArray): String = d.joinToString(",") { "%.4f".format(java.util.Locale.ROOT, it) }
    fun decodeDescriptor(s: String?): FloatArray? =
        s?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == Genome.DESCRIPTOR_SIZE }?.toFloatArray()
}
