package com.parallax.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Frequency analysis of a block of mono samples (−1..1) with a Hann window and a radix-2 FFT. */
class Spectrum(val size: Int) {
    init { require(size >= 16 && size and (size - 1) == 0) { "size must be a power of two" } }

    private val window = FloatArray(size) { i -> (0.5 - 0.5 * cos(2 * PI * i / (size - 1))).toFloat() }
    private val windowSum = window.sum()
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val cosTable = FloatArray(size / 2) { cos(-2 * PI * it / size).toFloat() }
    private val sinTable = FloatArray(size / 2) { sin(-2 * PI * it / size).toFloat() }

    /** Magnitude of each bin 0..size/2, scaled so a full-scale sine reads about 1.0 at its bin. */
    val magnitudes = FloatArray(size / 2 + 1)

    fun analyze(samples: FloatArray, offset: Int = 0): FloatArray {
        for (i in 0 until size) { re[i] = samples[offset + i] * window[i]; im[i] = 0f }
        fft()
        val scale = 2f / windowSum
        for (k in 0..size / 2) magnitudes[k] = sqrt(re[k] * re[k] + im[k] * im[k]) * scale
        return magnitudes
    }

    private fun fft() {
        // Bit-reversal permutation.
        var j = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            var start = 0
            while (start < size) {
                for (k in 0 until half) {
                    val c = cosTable[k * step]; val s = sinTable[k * step]
                    val a = start + k; val b = a + half
                    val xr = re[b] * c - im[b] * s
                    val xi = re[b] * s + im[b] * c
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
                start += len
            }
            len = len shl 1
        }
    }

    companion object {
        const val FLOOR_DB = -90f

        fun db(amplitude: Float): Float = if (amplitude <= 1e-9f) FLOOR_DB else max(FLOOR_DB, 20f * log10(amplitude))

        /** Edges of [count] bands spaced evenly on a log scale between [low] and [high] Hz. */
        fun bandEdges(count: Int, low: Float = 30f, high: Float = 16_000f): FloatArray {
            val a = ln(low.toDouble()); val b = ln(high.toDouble())
            return FloatArray(count + 1) { i -> kotlin.math.exp(a + (b - a) * i / count).toFloat() }
        }

        /** The loudest bin in each band, in dB. Bands narrower than one bin take the nearest bin. */
        fun bands(magnitudes: FloatArray, sampleRate: Int, edges: FloatArray, out: FloatArray = FloatArray(edges.size - 1)): FloatArray {
            val fftSize = (magnitudes.size - 1) * 2
            val binHz = sampleRate.toFloat() / fftSize
            val nyquist = magnitudes.size - 1
            for (i in 0 until edges.size - 1) {
                var lo = (edges[i] / binHz).toInt()
                var hi = (edges[i + 1] / binHz).toInt()
                lo = lo.coerceIn(1, nyquist); hi = hi.coerceIn(lo, nyquist)
                var peak = 0f
                for (k in lo..hi) peak = max(peak, magnitudes[k])
                out[i] = db(peak)
            }
            return out
        }

        /** The frequency of the loudest bin, refined by fitting a parabola through its neighbours. */
        fun peakHz(magnitudes: FloatArray, sampleRate: Int): Float {
            var k = 1
            for (i in 2 until magnitudes.size - 1) if (magnitudes[i] > magnitudes[k]) k = i
            val fftSize = (magnitudes.size - 1) * 2
            val a = magnitudes[k - 1]; val b = magnitudes[k]; val c = magnitudes.getOrElse(k + 1) { 0f }
            val d = a - 2 * b + c
            val shift = if (d != 0f) (0.5f * (a - c) / d).coerceIn(-0.5f, 0.5f) else 0f
            return (k + shift) * sampleRate / fftSize
        }
    }
}

/** Peak and RMS level of one channel over a block, with a falling peak hold for meters. */
class LevelMeter(private val holdMs: Int = 1500, private val fallDbPerSecond: Float = 20f) {
    var peakDb = Spectrum.FLOOR_DB; private set
    var rmsDb = Spectrum.FLOOR_DB; private set
    var holdDb = Spectrum.FLOOR_DB; private set
    private var heldForMs = 0

    fun update(samples: FloatArray, count: Int, elapsedMs: Int) {
        var peak = 0f
        var sum = 0.0
        for (i in 0 until count) { val v = samples[i]; peak = max(peak, kotlin.math.abs(v)); sum += v * v }
        peakDb = Spectrum.db(peak)
        rmsDb = if (count == 0) Spectrum.FLOOR_DB else Spectrum.db(sqrt(sum / count).toFloat())
        if (peakDb >= holdDb) { holdDb = peakDb; heldForMs = 0 }
        else {
            heldForMs += elapsedMs
            if (heldForMs > holdMs) holdDb = max(peakDb, holdDb - fallDbPerSecond * elapsedMs / 1000f)
        }
    }

    companion object {
        /** Where a dB value sits on a meter from [floor] dB (0) to 0 dB (1). */
        fun position(db: Float, floor: Float = -60f): Float = ((db - floor) / -floor).coerceIn(0f, 1f)
    }
}
