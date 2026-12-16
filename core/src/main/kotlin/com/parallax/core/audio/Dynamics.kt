package com.parallax.core.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** What the in-app dynamics stage does to the sound. */
enum class DynamicsMode {
    OFF,
    /** Slow automatic gain toward a steady level, so quiet and loud videos end up closer. */
    LEVEL,
    /** Fast compression of loud peaks with make-up gain, for listening quietly at night. */
    NIGHT,
}

private fun dbToGain(db: Float): Float = 10f.pow(db / 20f)
private fun gainToDb(g: Float): Float = 20f * log10(max(g, 1e-9f))

/**
 * In-app dynamics for interleaved PCM frames scaled to -1..1. Channels are linked: one gain is
 * worked out per frame from the loudest channel and applied to all of them, so the stereo image
 * doesn't shift. Every mode ends in a peak limiter at [CEILING_DB], so nothing it adds can clip.
 */
class Dynamics(private val sampleRate: Int, private val channels: Int) {
    var mode: DynamicsMode = DynamicsMode.OFF

    // Night mode: compressor state, as gain reduction in dB.
    private var reductionDb = 0f
    // Level mode: smoothed mean square and the current gain in dB.
    private var meanSquare = 0f
    private var levelGainDb = 0f
    // Limiter state.
    private var limiterGain = 1f

    private fun coeff(ms: Float): Float = exp(-1f / (sampleRate * ms / 1000f))
    private val nightAttack = coeff(5f)
    private val nightRelease = coeff(250f)
    private val levelWindow = coeff(400f)
    private val levelRise = coeff(3000f)
    private val levelFall = coeff(600f)
    private val limiterRelease = coeff(80f)

    fun reset() {
        reductionDb = 0f; meanSquare = 0f; levelGainDb = 0f; limiterGain = 1f
    }

    /** Processes [frames] interleaved frames of [buffer] in place. */
    fun process(buffer: FloatArray, frames: Int) {
        if (mode == DynamicsMode.OFF) return
        var i = 0
        repeat(frames) {
            var peak = 0f
            var sq = 0f
            for (c in 0 until channels) {
                val s = buffer[i + c]
                peak = max(peak, abs(s))
                sq += s * s
            }
            val gain = when (mode) {
                DynamicsMode.NIGHT -> nightGain(peak)
                DynamicsMode.LEVEL -> levelGain(sq / channels)
                DynamicsMode.OFF -> 1f
            }
            val limited = limit(peak * gain) * gain
            for (c in 0 until channels) buffer[i + c] = (buffer[i + c] * limited).coerceIn(-1f, 1f)
            i += channels
        }
    }

    private fun nightGain(peak: Float): Float {
        val levelDb = gainToDb(peak)
        val over = levelDb - NIGHT_THRESHOLD_DB
        val target = if (over > 0f) over * (1f - 1f / NIGHT_RATIO) else 0f
        val k = if (target > reductionDb) nightAttack else nightRelease
        reductionDb = target + k * (reductionDb - target)
        return dbToGain(NIGHT_MAKEUP_DB - reductionDb)
    }

    private fun levelGain(frameMeanSquare: Float): Float {
        meanSquare = frameMeanSquare + levelWindow * (meanSquare - frameMeanSquare)
        val rmsDb = gainToDb(sqrt(meanSquare))
        // Below the gate (silence, room tone) the gain holds instead of rising into the noise.
        if (rmsDb > LEVEL_GATE_DB) {
            val target = (LEVEL_TARGET_DB - rmsDb).coerceIn(-LEVEL_MAX_CUT_DB, LEVEL_MAX_BOOST_DB)
            val k = if (target < levelGainDb) levelFall else levelRise
            levelGainDb = target + k * (levelGainDb - target)
        }
        return dbToGain(levelGainDb)
    }

    /** Returns the extra gain needed to keep [level] under the ceiling, with a smooth release. */
    private fun limit(level: Float): Float {
        val ceiling = CEILING
        val needed = if (level > ceiling) ceiling / level else 1f
        limiterGain = if (needed < limiterGain) needed else needed + limiterRelease * (limiterGain - needed)
        return min(limiterGain, 1f)
    }

    companion object {
        const val CEILING_DB = -1f
        private val CEILING = dbToGain(CEILING_DB)
        const val NIGHT_THRESHOLD_DB = -30f
        const val NIGHT_RATIO = 4f
        const val NIGHT_MAKEUP_DB = 9f
        const val LEVEL_TARGET_DB = -20f
        const val LEVEL_GATE_DB = -50f
        const val LEVEL_MAX_BOOST_DB = 12f
        const val LEVEL_MAX_CUT_DB = 12f
    }
}

/**
 * Voice focus for stereo: keeps the centre (where dialogue usually sits) and lowers what differs
 * between the channels (music, effects, ambience). It only ever lowers, so it can't clip.
 */
object VoiceFocus {
    /** [strength] 0..1; at 1 the side signal is cut by 80 %. */
    fun apply(left: Float, right: Float, strength: Float, out: FloatArray) {
        val mid = (left + right) * 0.5f
        val side = (left - right) * 0.5f * (1f - 0.8f * strength.coerceIn(0f, 1f))
        out[0] = mid + side
        out[1] = mid - side
    }
}

/** Audio delay sync: how many frames to add as silence (positive) or skip (negative) after a seek. */
object AudioDelay {
    const val MAX_MS = 2_000

    fun frames(delayMs: Int, sampleRate: Int): Long = delayMs.coerceIn(-MAX_MS, MAX_MS).toLong() * sampleRate / 1000
}
