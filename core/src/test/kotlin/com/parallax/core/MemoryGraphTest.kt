package com.parallax.core

import com.parallax.core.library.LinkReason
import com.parallax.core.library.MemoryGraph
import com.parallax.core.library.MemoryNode
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MemoryGraphTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 5, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun recordingTimeGivesEventAndSameDayLinks() {
        val a = MemoryNode(1, at(3, 10), "Camera")
        val b = MemoryNode(2, at(3, 11, 30), "Camera")
        val c = MemoryNode(3, at(3, 20), "Downloads")
        val d = MemoryNode(4, at(9, 10), "Downloads")
        val links = MemoryGraph.related(a, listOf(b, c, d), zone)
        assertEquals(listOf(2L, 3L), links.map { it.to })
        assertEquals(listOf(LinkReason.RECORDED_TOGETHER, LinkReason.SAME_FOLDER), links[0].evidence.map { it.reason })
        assertEquals("90", links[0].evidence[0].detail)
        assertEquals(listOf(LinkReason.SAME_DAY), links[1].evidence.map { it.reason })
    }

    @Test
    fun userTagsPlaylistsAndLooks() {
        val look = FloatArray(20) { 1f }
        val a = MemoryNode(1, null, null, tags = setOf("beach", "sunset"), playlists = setOf(7), descriptor = look)
        val b = MemoryNode(2, null, null, tags = setOf("sunset"), playlists = setOf(7, 8), descriptor = look)
        val c = MemoryNode(3, null, null, descriptor = FloatArray(20) { if (it == 0) 1f else 0f })
        val links = MemoryGraph.related(a, listOf(b, c), zone)
        assertEquals(1, links.size) // c looks different and shares nothing
        val reasons = links[0].evidence.map { it.reason }
        assertEquals(listOf(LinkReason.SHARED_TAG, LinkReason.SAME_PLAYLIST, LinkReason.SIMILAR_LOOK), reasons)
        assertTrue(links[0].evidence.last().isEstimate)
    }

    @Test
    fun lookAloneIsMarkedAsAnEstimate() {
        val look = FloatArray(20) { 1f }
        val links = MemoryGraph.related(MemoryNode(1, null, null, descriptor = look), listOf(MemoryNode(2, null, null, descriptor = look)), zone)
        assertTrue(links.single().estimateOnly)
    }

    @Test
    fun eventsSplitOnLongGaps() {
        val nodes = listOf(
            MemoryNode(1, at(3, 10), null), MemoryNode(2, at(3, 12), null), MemoryNode(3, at(3, 14, 30), null),
            MemoryNode(4, at(4, 9), null),
            MemoryNode(5, at(6, 18), null), MemoryNode(6, at(6, 18, 5), null),
            MemoryNode(7, null, null),
        )
        val events = MemoryGraph.events(nodes)
        assertEquals(listOf(listOf(1L, 2L, 3L), listOf(5L, 6L)), events.map { it.ids })
        assertEquals(at(3, 10), events[0].startMs)
    }
}
