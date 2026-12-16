package com.parallax.core

import com.parallax.core.discover.DiscoverEngine
import com.parallax.core.discover.SectionKind
import com.parallax.core.format.Formatters
import com.parallax.core.model.Orientation
import com.parallax.core.model.VideoFacts
import com.parallax.core.query.LibraryFilter
import com.parallax.core.query.LibraryQuery
import com.parallax.core.query.LibraryQueryEngine
import com.parallax.core.query.LongRange
import com.parallax.core.query.SortField
import com.parallax.core.query.SortOrder
import com.parallax.core.timeline.ReplayHeat
import com.parallax.core.timeline.TimeRange
import com.parallax.core.timeline.WatchRanges
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimelineAndQueryTest {
    private fun v(id: Long, dur: Long?, w: Int? = 1920, h: Int? = 1080, added: Long = 0, size: Long? = 100, rot: Int? = 0) = VideoFacts(
        id = id, title = "clip$id", folder = "Camera", mimeType = "video/mp4", durationMs = dur, sizeBytes = size,
        width = w, height = h, rotationDegrees = rot, frameRate = null, videoCodec = null, audioCodec = null,
        hasAudio = null, isHdr = null, subtitleTrackCount = null, dateAddedMs = added, dateModifiedMs = null,
        dateTakenMs = null, bitrate = null,
    )

    @Test fun mergeRanges() {
        val r = WatchRanges.add(listOf(TimeRange(0, 1000), TimeRange(5000, 6000)), TimeRange(1500, 5200))
        assertEquals(listOf(TimeRange(0, 6000)), r)
        assertEquals(listOf(TimeRange(6000, 10000)), WatchRanges.gaps(r, 10000))
        assertEquals(0.6f, WatchRanges.coverage(r, 10000))
        assertEquals(r, WatchRanges.decode(WatchRanges.encode(r)))
    }

    @Test fun heat() {
        var heat = IntArray(ReplayHeat.BUCKETS)
        heat = ReplayHeat.record(heat, TimeRange(0, 60_000), 120_000)
        heat = ReplayHeat.record(heat, TimeRange(0, 30_000), 120_000)
        assertEquals(2, heat[0])
        assertEquals(1, heat[40])
        assertEquals(0, heat[100])
        assertTrue(ReplayHeat.decode(ReplayHeat.encode(heat)).contentEquals(heat))
    }

    @Test fun unknownSortsLast() {
        val list = listOf(v(1, null), v(2, 5000), v(3, 1000))
        assertEquals(listOf(2L, 3L, 1L), LibraryQueryEngine.sort(list, SortOrder(SortField.DURATION, true)).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), LibraryQueryEngine.sort(list, SortOrder(SortField.DURATION, false)).map { it.id })
    }

    @Test fun filterOrientationAndUnknownDuration() {
        val list = listOf(v(1, 10_000, rot = 90), v(2, 10_000), v(3, null))
        val portrait = LibraryQueryEngine.apply(list, LibraryQuery(LibraryFilter(orientations = setOf(Orientation.PORTRAIT))), 0)
        assertEquals(listOf(1L), portrait.map { it.id })
        val longish = LibraryQueryEngine.apply(list, LibraryQuery(LibraryFilter(durationMs = LongRange(min = 5000))), 0)
        assertEquals(setOf(1L, 2L), longish.map { it.id }.toSet())
    }

    @Test fun discoverOnlyRealSections() {
        val now = 100L * 24 * 3600 * 1000
        val list = listOf(v(1, 60_000, added = now - 1000), v(2, 30 * 60_000, added = now - 1000).copy(positionMs = 5000, watchCount = 1, lastWatchedMs = now))
        val kinds = DiscoverEngine.sections(list, now).map { it.kind }
        assertTrue(SectionKind.CONTINUE in kinds)
        assertTrue(SectionKind.LONG_FORM in kinds)
        assertTrue(SectionKind.MOST_REPLAYED !in kinds)
        assertTrue(DiscoverEngine.sections(emptyList(), now).isEmpty())
    }

    @Test fun formatting() {
        assertEquals("1:15", Formatters.duration(75_000))
        assertEquals("1:02:05", Formatters.duration(3_725_000))
        assertEquals("--:--", Formatters.duration(null))
        assertEquals("4K", Formatters.resolutionLabel(3840, 2160))
        assertEquals("9:16", Formatters.aspectRatio(1080, 1920))
        assertEquals("H.265 (HEVC)", Formatters.codecName("video/hevc"))
    }
}
