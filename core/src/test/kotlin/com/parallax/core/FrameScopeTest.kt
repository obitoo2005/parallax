package com.parallax.core

import com.parallax.core.visual.FrameScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class FrameScopeTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun lumaUsesRec709() {
        assertEquals(255, FrameScope.luma8(argb(255, 255, 255)))
        assertEquals(0, FrameScope.luma8(argb(0, 0, 0)))
        assertEquals(182, FrameScope.luma8(argb(0, 255, 0)))
        assertEquals(54, FrameScope.luma8(argb(255, 0, 0)))
    }

    @Test
    fun histogramCountsChannelsAndClipping() {
        val px = intArrayOf(argb(255, 255, 255), argb(255, 255, 255), argb(0, 0, 0), argb(255, 0, 0))
        val h = FrameScope.histogram(px)
        assertEquals(3, h.red[255])
        assertEquals(1, h.red[0])
        assertEquals(2, h.luma[255])
        assertEquals(0.5f, h.clippedHighlights)
        assertEquals(0.25f, h.crushedShadows)
    }

    @Test
    fun waveformFoldsColumnsAndLevels() {
        // 4 x 2 frame: left half black, right half white.
        val b = argb(0, 0, 0); val w = argb(255, 255, 255)
        val px = intArrayOf(b, b, w, w, b, b, w, w)
        val wf = FrameScope.waveform(px, 4, 2, columns = 2, levels = 4)
        assertEquals(4, wf.count(0, 0))
        assertEquals(4, wf.count(1, 3))
        assertEquals(0, wf.count(0, 3))
        assertEquals(4, wf.max)
    }

    @Test
    fun sampleAveragesAndStaysInside() {
        val px = intArrayOf(argb(0, 0, 0), argb(200, 100, 50), argb(100, 100, 100), argb(100, 100, 100))
        val one = assertNotNull(FrameScope.sample(px, 2, 2, 1, 0))
        assertEquals("#C86432", one.hex)
        val edge = assertNotNull(FrameScope.sample(px, 2, 2, 5, -3, radius = 1))
        assertEquals(1, edge.x); assertEquals(0, edge.y); assertEquals(4, edge.pixels)
        assertEquals(100, edge.red); assertEquals(75, edge.green); assertEquals(63, edge.blue)
        assertEquals(Triple(20, 75, 78), one.hsv)
    }

    @Test
    fun safeAreaAndLoupe() {
        val title = FrameScope.safeArea(FrameScope.TITLE_SAFE)
        assertEquals(0.05f, title.left, 1e-5f)
        assertEquals(0.95f, title.bottom, 1e-5f)
        // 8x zoom of a 160 px view shows 20 frame pixels, pushed inside at the corner.
        val r = FrameScope.loupeSource(2, 1918, 1920, 1080, 8f, 160, 160)
        assertEquals(FrameScope.PixelRect(0, 1060, 20, 1080), r)
        val mid = FrameScope.loupeSource(960, 540, 1920, 1080, 4f, 160, 80)
        assertEquals(FrameScope.PixelRect(940, 530, 980, 550), mid)
    }
}
