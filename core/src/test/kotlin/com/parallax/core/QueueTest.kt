package com.parallax.core

import com.parallax.core.model.Orientation
import com.parallax.core.model.VideoFacts
import com.parallax.core.queue.DnaMatch
import com.parallax.core.queue.DnaRule
import com.parallax.core.queue.Exclusion
import com.parallax.core.queue.PlaybackDna
import com.parallax.core.queue.QuantumQueue
import com.parallax.core.queue.QueueRules
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QueueTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L

    private fun v(id: Long, minutes: Long?, folder: String = "Camera", portrait: Boolean = false, taken: Long = id * 1000, watched: Boolean = false, position: Long = 0) =
        VideoFacts(
            id = id, title = "v$id", folder = folder, mimeType = "video/mp4", durationMs = minutes?.let { it * 60_000 },
            sizeBytes = 1, width = if (portrait) 1080 else 1920, height = if (portrait) 1920 else 1080, rotationDegrees = 0,
            frameRate = 30f, videoCodec = null, audioCodec = null, hasAudio = true, isHdr = false, subtitleTrackCount = 0,
            dateAddedMs = taken, dateModifiedMs = null, dateTakenMs = taken, bitrate = null,
            completed = watched, watchCount = if (watched) 1 else 0, positionMs = position,
        )

    @Test fun fiveShortUnwatched() {
        val lib = (1L..10L).map { v(it, if (it % 2 == 0L) 2 else 10, watched = it == 2L) }
        val plan = QuantumQueue.build(lib, QueueRules(maxCount = 5, shorterThanMs = 3 * 60_000, skipWatched = true), 0, utc)
        assertEquals(listOf(4L, 6L, 8L, 10L), plan.videos.map { it.id })
        assertEquals(1, plan.excluded[Exclusion.WATCHED])
        assertEquals(5, plan.excluded[Exclusion.TOO_LONG])
    }

    @Test fun alternateFoldersAndStopAfter() {
        val lib = listOf(v(1, 5, "A"), v(2, 5, "A"), v(3, 5, "B"), v(4, 5, "B"), v(5, 5, "C"))
        val plan = QuantumQueue.build(lib, QueueRules(folders = listOf("A", "B"), alternateFolders = true, stopAfterMs = 16 * 60_000), 0, utc)
        assertEquals(listOf(1L, 3L, 2L), plan.videos.map { it.id })
        assertEquals(15 * 60_000L, plan.totalMs)
        assertEquals(1, plan.excluded[Exclusion.OVER_TIME])
    }

    @Test fun sameDayPortraitPinnedAndDeterministicShuffle() {
        val lib = listOf(v(1, 1, taken = 10 * day + 5), v(2, 1, taken = 10 * day + 99, portrait = true), v(3, 1, taken = 11 * day, portrait = true), v(4, 1, portrait = true, taken = 10 * day + 7))
        val plan = QuantumQueue.build(lib, QueueRules(sameDayAsVideoId = 1, orientation = Orientation.PORTRAIT, pinnedIds = listOf(1)), 0, utc)
        assertEquals(listOf(1L, 4L, 2L), plan.videos.map { it.id })
        val many = (1L..30L).map { v(it, 1) }
        val a = QuantumQueue.build(many, QueueRules(shuffle = true, seed = 7), 0, utc).videos.map { it.id }
        val b = QuantumQueue.build(many, QueueRules(shuffle = true, seed = 7), 0, utc).videos.map { it.id }
        assertEquals(a, b)
    }

    @Test fun unfinishedFirstAndUnknownLength() {
        val lib = listOf(v(1, 5), v(2, null), v(3, 5, position = 1000))
        val plan = QuantumQueue.build(lib, QueueRules(unfinishedFirst = true), 0, utc)
        assertEquals(3L, plan.videos.first().id)
        assertEquals(1, plan.unknownLengthCount)
    }

    @Test fun dnaResolvesByCategory() {
        val lecture = v(1, 50, folder = "Lectures")
        val rules = listOf(
            DnaRule(1, DnaMatch.Folder("lectures"), speed = 1.5f, subtitlesOn = true),
            DnaRule(2, DnaMatch.LongerThan(40 * 60_000), speed = 1.25f),
            DnaRule(3, DnaMatch.Folder("Lectures"), enabled = false, speed = 3f),
        )
        val r = PlaybackDna.resolve(lecture, rules, null)
        assertEquals(1.25f, r.speed)
        assertEquals(true, r.subtitlesOn)
        assertEquals(listOf(1L, 2L), r.fromRules)
        assertEquals(2f, PlaybackDna.resolve(lecture, rules, 2f).speed)
        assertNull(PlaybackDna.resolve(v(2, 1, folder = "Camera"), rules, null).speed)
    }
}
