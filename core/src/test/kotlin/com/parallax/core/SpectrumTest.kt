package com.parallax.core

import com.parallax.core.audio.LevelMeter
import com.parallax.core.audio.Spectrum
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpectrumTest {
    private fun sine(hz: Double, rate: Int, n: Int, amp: Double = 1.0) =
        FloatArray(n) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    @Test
    fun findsTheToneFrequency() {
        val s = Spectrum(2048)
        val mags = s.analyze(sine(1000.0, 48_000, 2048))
        assertEquals(1000f, Spectrum.peakHz(mags, 48_000), 15f)
        assertEquals(0f, Spectrum.db(mags.max()), 1.6f) // Hann scalloping costs at most about 1.4 dB
    }

    @Test
    fun loudestBandHoldsTheTone() {
        val s = Spectrum(4096)
        val mags = s.analyze(sine(440.0, 44_100, 4096, 0.5))
        val edges = Spectrum.bandEdges(24)
        val bands = Spectrum.bands(mags, 44_100, edges)
        val loudest = bands.indices.maxBy { bands[it] }
        assertTrue(440f >= edges[loudest] && 440f <= edges[loudest + 1], "band ${edges[loudest]}..${edges[loudest + 1]}")
        assertEquals(-6f, bands[loudest], 1.6f)
    }

    @Test
    fun silenceSitsAtTheFloor() {
        val s = Spectrum(1024)
        val bands = Spectrum.bands(s.analyze(FloatArray(1024)), 48_000, Spectrum.bandEdges(10))
        assertTrue(bands.all { it == Spectrum.FLOOR_DB })
    }

    @Test
    fun meterReadsSinePeakAndRms() {
        val m = LevelMeter()
        val x = sine(997.0, 48_000, 4800)
        m.update(x, x.size, 100)
        assertEquals(0f, m.peakDb, 0.05f)
        assertEquals(-3.01f, m.rmsDb, 0.05f)
        m.update(FloatArray(4800), 4800, 100)
        assertEquals(0f, m.holdDb, 0.05f) // still held
        repeat(20) { m.update(FloatArray(4800), 4800, 100) }
        assertTrue(m.holdDb < -10f)
        assertEquals(0.5f, LevelMeter.position(-30f), 1e-5f)
    }
}
