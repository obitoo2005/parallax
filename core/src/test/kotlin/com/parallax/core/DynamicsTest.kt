package com.parallax.core

import com.parallax.core.audio.AudioDelay
import com.parallax.core.audio.Dynamics
import com.parallax.core.audio.DynamicsMode
import com.parallax.core.audio.VoiceFocus
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DynamicsTest {
    private val rate = 48_000

    private fun tone(amplitude: Float, seconds: Float): FloatArray {
        val n = (rate * seconds).toInt()
        return FloatArray(n * 2) { i -> amplitude * sin(2.0 * Math.PI * 440 * (i / 2) / rate).toFloat() }
    }

    private fun peakOfTail(buf: FloatArray, tailFrames: Int): Float {
        var p = 0f
        for (i in buf.size - tailFrames * 2 until buf.size) p = maxOf(p, abs(buf[i]))
        return p
    }

    @Test
    fun offLeavesAudioAlone() {
        val d = Dynamics(rate, 2)
        val buf = tone(0.5f, 0.1f); val copy = buf.copyOf()
        d.process(buf, buf.size / 2)
        assertTrue(buf.contentEquals(copy))
    }

    @Test
    fun nightModeLiftsQuietAndHoldsLoudUnderCeiling() {
        val quiet = tone(0.02f, 1f)
        Dynamics(rate, 2).apply { mode = DynamicsMode.NIGHT }.process(quiet, quiet.size / 2)
        assertTrue(peakOfTail(quiet, 4800) > 0.04f, "quiet sound should be lifted")
        val loud = tone(1f, 1f)
        Dynamics(rate, 2).apply { mode = DynamicsMode.NIGHT }.process(loud, loud.size / 2)
        assertTrue(loud.all { abs(it) <= 0.8913f + 1e-3f }, "never above -1 dBFS")
        assertTrue(peakOfTail(loud, 4800) < 0.9f)
    }

    @Test
    fun levellingBringsQuietAndLoudCloser() {
        val quiet = tone(0.03f, 8f); val loud = tone(0.8f, 8f)
        Dynamics(rate, 2).apply { mode = DynamicsMode.LEVEL }.process(quiet, quiet.size / 2)
        Dynamics(rate, 2).apply { mode = DynamicsMode.LEVEL }.process(loud, loud.size / 2)
        val before = 0.8f / 0.03f
        val after = peakOfTail(loud, 4800) / peakOfTail(quiet, 4800)
        assertTrue(after < before / 4, "ratio $after should shrink from $before")
    }

    @Test
    fun voiceFocusKeepsCentreAndCutsSides() {
        val out = FloatArray(2)
        VoiceFocus.apply(0.5f, 0.5f, 1f, out)
        assertEquals(0.5f, out[0], 1e-6f); assertEquals(0.5f, out[1], 1e-6f)
        VoiceFocus.apply(0.5f, -0.5f, 1f, out)
        assertEquals(0.1f, out[0], 1e-6f); assertEquals(-0.1f, out[1], 1e-6f)
        VoiceFocus.apply(0.3f, 0.1f, 0f, out)
        assertEquals(0.3f, out[0], 1e-6f); assertEquals(0.1f, out[1], 1e-6f)
    }

    @Test
    fun delayFramesAreClamped() {
        assertEquals(4_800L, AudioDelay.frames(100, 48_000))
        assertEquals(-2_205L, AudioDelay.frames(-50, 44_100))
        assertEquals(96_000L, AudioDelay.frames(9_000, 48_000))
    }
}
