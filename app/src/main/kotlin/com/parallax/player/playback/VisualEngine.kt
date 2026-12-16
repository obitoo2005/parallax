package com.parallax.player.playback

import android.graphics.Color
import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.SingleColorLut
import com.parallax.core.visual.ColorMatrices
import com.parallax.core.visual.VisualAdjustments

/**
 * Builds the Media3 effect chain for display-only picture adjustments. The colour matrix and the
 * flip read the current adjustments on every frame, so slider changes apply without rebuilding the
 * chain. Gamma uses a lookup table, so a new gamma value needs a new chain.
 */
@OptIn(UnstableApi::class)
class VisualEngine {
    @Volatile private var colorMatrix: FloatArray = ColorMatrices.toColumnMajor(ColorMatrices.identity())
    @Volatile private var flipX = 1f
    @Volatile private var flipY = 1f

    var current: VisualAdjustments = VisualAdjustments()
        private set

    /** The gamma the installed chain was built with, or null when no chain is installed. */
    var installedGamma: Float? = null
        private set

    private val rgb = object : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = colorMatrix
        override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
    }

    private val flip = object : MatrixTransformation {
        override fun getMatrix(presentationTimeUs: Long): Matrix = Matrix().apply { setScale(flipX, flipY) }
        override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
    }

    fun update(a: VisualAdjustments) {
        current = a
        colorMatrix = ColorMatrices.toColumnMajor(ColorMatrices.forAdjustments(a))
        flipX = if (a.flipHorizontal) -1f else 1f
        flipY = if (a.flipVertical) -1f else 1f
    }

    /** True when [a] can be shown by the installed chain without rebuilding it. */
    fun fitsInstalled(a: VisualAdjustments): Boolean = installedGamma != null && installedGamma == a.gamma

    fun buildEffects(a: VisualAdjustments): List<Effect> {
        update(a)
        installedGamma = a.gamma
        val out = mutableListOf<Effect>(rgb, flip)
        if (a.hasGamma) out += SingleColorLut.createFromCube(gammaCube(a.gamma))
        return out
    }

    fun markUninstalled() { installedGamma = null }

    private fun gammaCube(gamma: Float): Array<Array<IntArray>> {
        val n = LUT_SIZE
        val level = IntArray(n) { i -> (ColorMatrices.gamma(i / (n - 1f), gamma) * 255f + 0.5f).toInt().coerceIn(0, 255) }
        return Array(n) { r -> Array(n) { g -> IntArray(n) { b -> Color.rgb(level[r], level[g], level[b]) } } }
    }

    private companion object { const val LUT_SIZE = 17 }
}
