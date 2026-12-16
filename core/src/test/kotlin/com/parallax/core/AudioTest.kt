package com.parallax.core

import com.parallax.core.audio.EqLevels
import com.parallax.core.audio.StereoMix
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioTest {
    private fun run(mix: StereoMix, l: Float, r: Float): FloatArray {
        val out = FloatArray(2)
        mix.mix(l, r, mix.gains(), out)
        return out
    }

    @Test
    fun neutralPassesThrough() {
        assertContentEquals(floatArrayOf(0.3f, -0.6f), run(StereoMix(), 0.3f, -0.6f))
        assertTrue(StereoMix().isNeutral)
    }

    @Test
    fun swapAndMono() {
        assertContentEquals(floatArrayOf(-0.6f, 0.3f), run(StereoMix(swap = true), 0.3f, -0.6f))
        val m = run(StereoMix(mono = true), 1f, 0f)
        assertEquals(0.5f, m[0]); assertEquals(0.5f, m[1])
    }

    @Test
    fun balanceOnlyLowersTheOtherSide() {
        val right = run(StereoMix(balance = 0.5f), 1f, 1f)
        assertEquals(0.5f, right[0]); assertEquals(1f, right[1])
        val left = run(StereoMix(balance = -1f), 1f, 1f)
        assertEquals(1f, left[0]); assertEquals(0f, left[1])
        // Never louder than the source.
        for (b in listOf(-1f, -0.3f, 0f, 0.7f, 1f)) for (mono in listOf(false, true)) for (swap in listOf(false, true)) {
            val o = run(StereoMix(b, mono, swap), 1f, 1f)
            assertTrue(o[0] <= 1f && o[1] <= 1f)
        }
    }

    @Test
    fun eqLevelsDecodeClampsAndPads() {
        assertEquals(listOf(300, -1500, 0, 0), EqLevels.decode("300,-9000,x", 4, -1500, 1500))
        assertEquals("1,2", EqLevels.encode(listOf(1, 2)))
    }
}
