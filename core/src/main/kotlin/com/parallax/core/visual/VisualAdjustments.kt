package com.parallax.core.visual

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class ColorMode { NORMAL, GRAYSCALE, SEPIA, NEGATIVE }

/** Colour-vision assistance. These are approximate corrections, not medical aids. */
enum class ColorAssist { NONE, PROTANOPIA, DEUTERANOPIA, TRITANOPIA }

/**
 * Display-only picture adjustments. They are applied while the video plays and never change the
 * file. Every value's neutral point is the default, so [isNeutral] is true for a fresh instance.
 */
data class VisualAdjustments(
    /** -1..1, added light. */
    val brightness: Float = 0f,
    /** -1..1, spread around mid grey. */
    val contrast: Float = 0f,
    /** -1..1, -1 removes colour. */
    val saturation: Float = 0f,
    /** Degrees, -180..180. */
    val hue: Float = 0f,
    /** Stops, -2..2. */
    val exposure: Float = 0f,
    /** 0.5..2, 1 is neutral. Applied with a colour lookup table. */
    val gamma: Float = 1f,
    /** -1 cool .. 1 warm. */
    val temperature: Float = 0f,
    /** -1 green .. 1 magenta. */
    val tint: Float = 0f,
    val mode: ColorMode = ColorMode.NORMAL,
    /** 0..1, less blue light. */
    val blueLight: Float = 0f,
    /** Dim and warm for dark rooms. */
    val night: Boolean = false,
    val assist: ColorAssist = ColorAssist.NONE,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
) {
    val isNeutral: Boolean get() = this == VisualAdjustments()
    val colorIsNeutral: Boolean get() = copy(gamma = 1f, flipHorizontal = false, flipVertical = false) == VisualAdjustments()
    val hasGamma: Boolean get() = gamma != 1f
    val hasFlip: Boolean get() = flipHorizontal || flipVertical
}

/**
 * 4×4 affine colour matrices over (r, g, b, 1). Stored row-major here; [toColumnMajor] gives the
 * layout OpenGL and Media3 expect.
 */
object ColorMatrices {
    private const val LR = 0.2126f
    private const val LG = 0.7152f
    private const val LB = 0.0722f

    fun identity() = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f,
    )

    /** a × b, so b is applied first. */
    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (r in 0 until 4) for (c in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[r * 4 + k] * b[k * 4 + c]
            out[r * 4 + c] = s
        }
        return out
    }

    fun toColumnMajor(m: FloatArray): FloatArray = FloatArray(16) { i -> m[(i % 4) * 4 + i / 4] }

    fun apply(m: FloatArray, r: Float, g: Float, b: Float): FloatArray = floatArrayOf(
        m[0] * r + m[1] * g + m[2] * b + m[3],
        m[4] * r + m[5] * g + m[6] * b + m[7],
        m[8] * r + m[9] * g + m[10] * b + m[11],
    )

    fun scale(r: Float, g: Float, b: Float) = floatArrayOf(
        r, 0f, 0f, 0f,
        0f, g, 0f, 0f,
        0f, 0f, b, 0f,
        0f, 0f, 0f, 1f,
    )

    private fun from3(m: FloatArray, offset: Float = 0f) = floatArrayOf(
        m[0], m[1], m[2], offset,
        m[3], m[4], m[5], offset,
        m[6], m[7], m[8], offset,
        0f, 0f, 0f, 1f,
    )

    fun brightnessContrast(brightness: Float, contrast: Float): FloatArray {
        val k = 1f + contrast.coerceIn(-1f, 1f)
        val offset = 0.5f * (1f - k) + brightness.coerceIn(-1f, 1f) * 0.3f
        return floatArrayOf(
            k, 0f, 0f, offset,
            0f, k, 0f, offset,
            0f, 0f, k, offset,
            0f, 0f, 0f, 1f,
        )
    }

    fun saturation(amount: Float): FloatArray {
        val s = 1f + amount.coerceIn(-1f, 1f)
        val ir = (1 - s) * LR; val ig = (1 - s) * LG; val ib = (1 - s) * LB
        return from3(floatArrayOf(ir + s, ig, ib, ir, ig + s, ib, ir, ig, ib + s))
    }

    /** Luminance-preserving hue rotation. */
    fun hue(degrees: Float): FloatArray {
        val a = Math.toRadians(degrees.toDouble())
        val c = cos(a).toFloat(); val s = sin(a).toFloat()
        return from3(
            floatArrayOf(
                LR + c * (1 - LR) + s * -LR, LG + c * -LG + s * -LG, LB + c * -LB + s * (1 - LB),
                LR + c * -LR + s * 0.143f, LG + c * (1 - LG) + s * 0.140f, LB + c * -LB + s * -0.283f,
                LR + c * -LR + s * -(1 - LR), LG + c * -LG + s * LG, LB + c * (1 - LB) + s * LB,
            ),
        )
    }

    fun grayscale() = from3(floatArrayOf(LR, LG, LB, LR, LG, LB, LR, LG, LB))

    fun sepia() = from3(floatArrayOf(0.393f, 0.769f, 0.189f, 0.349f, 0.686f, 0.168f, 0.272f, 0.534f, 0.131f))

    fun negative() = floatArrayOf(
        -1f, 0f, 0f, 1f,
        0f, -1f, 0f, 1f,
        0f, 0f, -1f, 1f,
        0f, 0f, 0f, 1f,
    )

    // Machado et al. (2009) dichromacy simulation, severity 1.
    private val SIM_PROTAN = floatArrayOf(0.152286f, 1.052583f, -0.204868f, 0.114503f, 0.786281f, 0.099216f, -0.003882f, -0.048116f, 1.051998f)
    private val SIM_DEUTAN = floatArrayOf(0.367322f, 0.860646f, -0.227968f, 0.280085f, 0.672501f, 0.047413f, -0.011820f, 0.042940f, 0.968881f)
    private val SIM_TRITAN = floatArrayOf(1.255528f, -0.076749f, -0.178779f, -0.078411f, 0.930809f, 0.147602f, 0.004733f, 0.691367f, 0.303900f)

    /**
     * Daltonisation: the colour difference a viewer can't see is shifted into channels they can.
     * corrected = c + E × (c − simulate(c)).
     */
    fun assist(kind: ColorAssist): FloatArray {
        val sim = when (kind) {
            ColorAssist.NONE -> return identity()
            ColorAssist.PROTANOPIA -> SIM_PROTAN
            ColorAssist.DEUTERANOPIA -> SIM_DEUTAN
            ColorAssist.TRITANOPIA -> SIM_TRITAN
        }
        val e = floatArrayOf(0f, 0f, 0f, 0.7f, 1f, 0f, 0.7f, 0f, 1f)
        // I - S
        val d = FloatArray(9) { i -> (if (i % 4 == 0) 1f else 0f) - sim[i] }
        val ed = FloatArray(9)
        for (r in 0 until 3) for (c in 0 until 3) {
            var s = 0f
            for (k in 0 until 3) s += e[r * 3 + k] * d[k * 3 + c]
            ed[r * 3 + c] = s
        }
        return from3(FloatArray(9) { i -> (if (i % 4 == 0) 1f else 0f) + ed[i] })
    }

    /** The whole colour chain for [a], gamma and geometry excluded. Row-major. */
    fun forAdjustments(a: VisualAdjustments): FloatArray {
        var m = identity()
        fun then(next: FloatArray) { m = multiply(next, m) }
        if (a.exposure != 0f) { val k = 2f.pow(a.exposure.coerceIn(-2f, 2f)); then(scale(k, k, k)) }
        if (a.temperature != 0f || a.tint != 0f) {
            val t = a.temperature.coerceIn(-1f, 1f) * 0.12f
            val g = 1f - a.tint.coerceIn(-1f, 1f) * 0.10f
            then(scale(1f + t, g, 1f - t))
        }
        if (a.brightness != 0f || a.contrast != 0f) then(brightnessContrast(a.brightness, a.contrast))
        if (a.saturation != 0f) then(saturation(a.saturation))
        if (a.hue != 0f) then(hue(a.hue))
        when (a.mode) {
            ColorMode.NORMAL -> Unit
            ColorMode.GRAYSCALE -> then(grayscale())
            ColorMode.SEPIA -> then(sepia())
            ColorMode.NEGATIVE -> then(negative())
        }
        if (a.assist != ColorAssist.NONE) then(assist(a.assist))
        if (a.blueLight > 0f) { val x = a.blueLight.coerceIn(0f, 1f); then(scale(1f, 1f - 0.2f * x, 1f - 0.65f * x)) }
        if (a.night) then(scale(0.62f, 0.52f, 0.38f))
        return m
    }

    /** Gamma curve value for one 0..1 channel value. */
    fun gamma(v: Float, gamma: Float): Float = v.coerceIn(0f, 1f).pow(1f / gamma.coerceIn(0.2f, 5f))
}
