package com.parallax.core.audio

/**
 * Stereo channel mixing applied to decoded audio inside the app: left/right balance, mono and
 * channel swap. It never raises any channel above its original level, so it cannot make audio
 * louder than the source.
 */
data class StereoMix(
    /** -1 full left .. 1 full right. */
    val balance: Float = 0f,
    val mono: Boolean = false,
    val swap: Boolean = false,
) {
    val isNeutral: Boolean get() = balance == 0f && !mono && !swap

    /**
     * Gains as (leftFromLeft, leftFromRight, rightFromLeft, rightFromRight). Balance uses a linear
     * taper that only lowers the opposite side, so centre stays at full level.
     */
    fun gains(): FloatArray {
        val b = balance.coerceIn(-1f, 1f)
        val leftLevel = if (b > 0f) 1f - b else 1f
        val rightLevel = if (b < 0f) 1f + b else 1f
        var ll: Float; var lr: Float; var rl: Float; var rr: Float
        if (mono) {
            ll = 0.5f; lr = 0.5f; rl = 0.5f; rr = 0.5f
        } else if (swap) {
            ll = 0f; lr = 1f; rl = 1f; rr = 0f
        } else {
            ll = 1f; lr = 0f; rl = 0f; rr = 1f
        }
        ll *= leftLevel; lr *= leftLevel
        rl *= rightLevel; rr *= rightLevel
        return floatArrayOf(ll, lr, rl, rr)
    }

    /** Mixes one stereo frame in place in [out] (size 2). */
    fun mix(left: Float, right: Float, g: FloatArray, out: FloatArray) {
        out[0] = g[0] * left + g[1] * right
        out[1] = g[2] * left + g[3] * right
    }
}

/** Equalizer levels stored as comma-separated millibels. */
object EqLevels {
    fun encode(levels: List<Int>): String = levels.joinToString(",")

    fun decode(text: String, bands: Int, min: Int, max: Int): List<Int> {
        val parsed = text.split(',').mapNotNull { it.trim().toIntOrNull() }
        return List(bands) { i -> (parsed.getOrNull(i) ?: 0).coerceIn(min, max) }
    }
}
