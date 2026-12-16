package com.parallax.core

import com.parallax.core.vision.FocusPath
import com.parallax.core.vision.FocusPoint
import com.parallax.core.vision.GrayFrame
import com.parallax.core.vision.RegionTracker
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegionTrackerTest {
    /** A textured background with a bright patterned square at (sx, sy). */
    private fun scene(sx: Int, sy: Int, seed: Int = 1, w: Int = 160, h: Int = 120): GrayFrame {
        val bg = Random(seed)
        val px = FloatArray(w * h) { 0.2f + 0.1f * bg.nextFloat() }
        for (y in 0 until 20) for (x in 0 until 20) {
            px[(sy + y) * w + sx + x] = if ((x / 4 + y / 4) % 2 == 0) 0.95f else 0.55f
        }
        return GrayFrame(w, h, px)
    }

    @Test
    fun followsAMovingSquare() {
        val t = RegionTracker(scene(40, 30), 40, 30, 20, 20)
        var sx = 40; var sy = 30
        repeat(6) { k ->
            sx += 5; sy += 3
            val m = t.step(scene(sx, sy, seed = 2 + k))
            assertEquals(sx, m.x); assertEquals(sy, m.y)
            assertTrue(m.score > 0.9f, "score ${m.score}")
        }
    }

    @Test
    fun lowConfidenceWhenTheSubjectIsGone() {
        val t = RegionTracker(scene(40, 30), 40, 30, 20, 20)
        val rnd = Random(9)
        val noise = GrayFrame(160, 120, FloatArray(160 * 120) { 0.2f + 0.1f * rnd.nextFloat() })
        assertTrue(t.step(noise).score < FocusPath.LOW_CONFIDENCE)
    }

    @Test
    fun nccOfIdenticalPatchIsOne() {
        val f = scene(10, 10)
        val patch = f.crop(10, 10, 20, 20)
        assertEquals(1f, RegionTracker.ncc(f, patch, 10, 10), 1e-4f)
    }

    @Test
    fun pathBlendsBetweenPoints() {
        val pts = listOf(
            FocusPoint(0, 0.2f, 0.4f, 0.1f, 0.1f, 1f),
            FocusPoint(1000, 0.6f, 0.4f, 0.3f, 0.1f, 0.5f),
        )
        val mid = assertNotNull(FocusPath.at(pts, 500))
        assertEquals(0.4f, mid.centerX, 1e-5f); assertEquals(0.2f, mid.width, 1e-5f); assertEquals(0.5f, mid.confidence)
        assertNull(FocusPath.at(pts, 1500))
        assertEquals(listOf(pts[1]), FocusPath.lowConfidence(pts))
    }

    @Test
    fun viewKeepsTheBoxCentredWithoutShowingPastTheEdges() {
        val v = FocusPath.view(FocusPoint(0, 0.5f, 0.5f, 0.25f, 0.5f, 1f), 1000f, 500f)
        assertEquals(2f, v.zoom); assertEquals(0f, v.translateX, 1e-4f); assertEquals(0f, v.translateY, 1e-4f)
        val corner = FocusPath.view(FocusPoint(0, 0.05f, 0.95f, 0.2f, 0.2f, 1f), 1000f, 500f)
        assertEquals(4f, corner.zoom)
        assertEquals(1500f, corner.translateX) // limit (4 - 1) * 1000 / 2
        assertEquals(-750f, corner.translateY)
    }
}
