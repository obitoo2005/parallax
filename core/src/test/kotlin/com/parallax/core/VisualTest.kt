package com.parallax.core

import com.parallax.core.visual.ColorAssist
import com.parallax.core.visual.ColorMatrices
import com.parallax.core.visual.ColorMode
import com.parallax.core.visual.VisualAdjustments
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VisualTest {
    private fun near(a: Float, b: Float) = assertEquals(b, a, 0.002f)

    @Test fun neutralIsIdentity() {
        assertTrue(VisualAdjustments().isNeutral)
        assertContentEquals(ColorMatrices.identity(), ColorMatrices.forAdjustments(VisualAdjustments()))
    }

    @Test fun negativeInverts() {
        val m = ColorMatrices.forAdjustments(VisualAdjustments(mode = ColorMode.NEGATIVE))
        val out = ColorMatrices.apply(m, 0f, 0.25f, 1f)
        near(out[0], 1f); near(out[1], 0.75f); near(out[2], 0f)
    }

    @Test fun grayscaleEqualizesChannels() {
        val out = ColorMatrices.apply(ColorMatrices.forAdjustments(VisualAdjustments(mode = ColorMode.GRAYSCALE)), 0.9f, 0.2f, 0.4f)
        near(out[0], out[1]); near(out[1], out[2])
    }

    @Test fun saturationMinusOneIsGray() {
        val out = ColorMatrices.apply(ColorMatrices.forAdjustments(VisualAdjustments(saturation = -1f)), 0.9f, 0.2f, 0.4f)
        near(out[0], out[1]); near(out[1], out[2])
    }

    @Test fun hueRotationKeepsGray() {
        val out = ColorMatrices.apply(ColorMatrices.hue(120f), 0.5f, 0.5f, 0.5f)
        near(out[0], 0.5f); near(out[1], 0.5f); near(out[2], 0.5f)
    }

    @Test fun contrastKeepsMidGrey() {
        val out = ColorMatrices.apply(ColorMatrices.brightnessContrast(0f, 0.8f), 0.5f, 0.5f, 0.5f)
        near(out[0], 0.5f)
    }

    @Test fun assistLeavesGrayAlone() {
        for (k in ColorAssist.entries) {
            val out = ColorMatrices.apply(ColorMatrices.assist(k), 0.4f, 0.4f, 0.4f)
            near(out[0], 0.4f); near(out[1], 0.4f); near(out[2], 0.4f)
        }
    }

    @Test fun columnMajorTransposes() {
        val m = FloatArray(16) { it.toFloat() }
        val c = ColorMatrices.toColumnMajor(m)
        assertEquals(4f, c[1]); assertEquals(1f, c[4]); assertEquals(3f, c[12])
    }

    @Test fun exposureDoubles() {
        val out = ColorMatrices.apply(ColorMatrices.forAdjustments(VisualAdjustments(exposure = 1f)), 0.2f, 0.1f, 0.3f)
        near(out[0], 0.4f); near(out[2], 0.6f)
    }
}

class VisualCodecTest {
    @org.junit.Test
    fun roundTripsEveryField() {
        val a = com.parallax.core.visual.VisualAdjustments(
            brightness = 0.2f, contrast = -0.3f, saturation = 0.5f, hue = 30f, exposure = 1f, gamma = 1.4f,
            temperature = 0.4f, tint = -0.2f, mode = com.parallax.core.visual.ColorMode.SEPIA, blueLight = 0.6f,
            night = true, assist = com.parallax.core.visual.ColorAssist.DEUTERANOPIA, flipHorizontal = true, flipVertical = true,
        )
        kotlin.test.assertEquals(a, com.parallax.core.visual.VisualCodec.decode(com.parallax.core.visual.VisualCodec.encode(a)))
    }

    @org.junit.Test
    fun neutralEncodesEmptyAndIgnoresJunk() {
        val c = com.parallax.core.visual.VisualCodec
        kotlin.test.assertEquals("", c.encode(com.parallax.core.visual.VisualAdjustments()))
        val d = c.decode("br=9;zz=1;ga=NaN;mo=BOGUS;;=3")
        kotlin.test.assertEquals(1f, d.brightness)
        kotlin.test.assertEquals(1f, d.gamma)
        kotlin.test.assertEquals(com.parallax.core.visual.ColorMode.NORMAL, d.mode)
    }

    @org.junit.Test
    fun presetsRoundTrip() {
        val c = com.parallax.core.visual.VisualCodec
        val list = listOf(
            com.parallax.core.visual.VisualCodec.Preset("Warm\tnight", com.parallax.core.visual.VisualAdjustments(temperature = 0.5f, night = true)),
            com.parallax.core.visual.VisualCodec.Preset("Plain", com.parallax.core.visual.VisualAdjustments()),
        )
        val back = c.decodePresets(c.encodePresets(list))
        kotlin.test.assertEquals(listOf("Warm night", "Plain"), back.map { it.name })
        kotlin.test.assertEquals(list.map { it.adjustments }, back.map { it.adjustments })
    }
}
