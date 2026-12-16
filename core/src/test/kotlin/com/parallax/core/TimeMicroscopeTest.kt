package com.parallax.core

import com.parallax.core.timeline.TimeMicroscope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeMicroscopeTest {
    @Test fun levelsNarrowFromHoursToFrames() {
        val levels = TimeMicroscope.levels(2 * 3_600_000L, 25f)
        assertEquals(listOf(7_200_000L, 3_600_000L, 600_000L, 60_000L, 10_000L, 1_000L, 320L), levels.map { it.spanMs })
        assertTrue(levels.last().isFrames)
        assertEquals(listOf(false, false, false, false, true, true, true), levels.map { it.exact })
    }

    @Test fun shortVideoWithoutFrameRate() {
        val levels = TimeMicroscope.levels(90_000L, null)
        assertEquals(listOf(90_000L, 60_000L, 10_000L, 1_000L), levels.map { it.spanMs })
        assertTrue(levels.none { it.isFrames })
        assertEquals(listOf(500L), TimeMicroscope.levels(500, null).map { it.spanMs })
    }

    @Test fun cellsStayInsideTheVideo() {
        val level = TimeMicroscope.Level(60_000, null, false)
        val cells = TimeMicroscope.cells(level, 5_000, 600_000)
        assertEquals(8, cells.size)
        assertEquals(3_750L, cells.first())
        assertEquals(56_250L, cells.last())
        assertTrue(TimeMicroscope.cells(level, 599_000, 600_000).all { it in 540_000L..599_999L })
    }

    @Test fun frameCellsSnapToTheFrameGrid() {
        val level = TimeMicroscope.levels(10_000L, 25f).last()
        val cells = TimeMicroscope.cells(level, 1_010, 10_000)
        assertEquals(listOf(840L, 880L, 920L, 960L, 1_000L, 1_040L, 1_080L, 1_120L), cells)
        assertEquals(listOf(0L, 40L, 80L, 120L), TimeMicroscope.cells(level, 0, 10_000))
        assertEquals(1_330L, TimeMicroscope.shift(level, 1_010, 1, 10_000))
    }

    @Test fun livingFramesSnapToSteps() {
        assertEquals(1_000L, TimeMicroscope.livingFrame(0f, 80_000))
        assertEquals(1_000L, TimeMicroscope.livingFrame(0.02f, 80_000))
        assertEquals(79_000L, TimeMicroscope.livingFrame(1f, 80_000))
        assertEquals(41_000L, TimeMicroscope.livingFrame(0.5f, 80_000))
        assertEquals(0L, TimeMicroscope.livingFrame(0.5f, 0))
    }
}
