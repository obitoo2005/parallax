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

class SubtitleLabTest {
    private val cues = listOf(
        com.parallax.core.subtitle.SubtitleCue(1, 1_000, 2_000, "one"),
        com.parallax.core.subtitle.SubtitleCue(2, 1_500, 3_000, "two"),
        com.parallax.core.subtitle.SubtitleCue(3, 10_000, 11_000, "three"),
    )

    @Test
    fun activeCuesFindsOverlaps() {
        val t = com.parallax.core.subtitle.SubtitleTools
        assertEquals(listOf("one", "two"), t.activeCues(cues, 1_700).map { it.text })
        assertEquals(emptyList(), t.activeCues(cues, 5_000))
        assertEquals(emptyList(), t.activeCues(cues, 2_999 + 1))
    }

    @Test
    fun adjustAppliesSpeedThenDelayAndDropsNegative() {
        val t = com.parallax.core.subtitle.SubtitleTools
        val shifted = t.adjust(cues, delayMs = -2_500)
        assertEquals(listOf("two", "three"), shifted.map { it.text })
        assertEquals(0L, shifted[0].startMs)
        assertEquals(7_500L, shifted[1].startMs)
        val scaled = t.adjust(cues, delayMs = 500, factor = 2.0)
        assertEquals(2_500L, scaled[0].startMs)
        assertEquals(4_500L, scaled[0].endMs)
        kotlin.test.assertSame(cues, t.adjust(cues, 0))
    }
}
