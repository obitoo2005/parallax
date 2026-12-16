package com.parallax.core

import com.parallax.core.library.SmartMatch
import com.parallax.core.library.SmartPlaylist
import com.parallax.core.library.SmartPlaylists
import com.parallax.core.library.SmartRule
import com.parallax.core.library.SmartRuleKind
import com.parallax.core.model.VideoFacts
import com.parallax.core.query.SortField
import com.parallax.core.query.SortOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class SmartPlaylistsTest {
    private val now = 1_000L * 86_400_000L
    private val day = 86_400_000L

    private fun video(
        id: Long, title: String = "v$id", minutes: Long? = 10, addedDaysAgo: Long = 30,
        watchedDaysAgo: Long? = null, watchCount: Int = 0, position: Long = 0, completed: Boolean = false,
        favorite: Boolean = false, folder: String? = "Movies",
    ) = VideoFacts(
        id = id, title = title, folder = folder, mimeType = null, durationMs = minutes?.times(60_000),
        sizeBytes = null, width = 1920, height = 1080, rotationDegrees = 0, frameRate = null, videoCodec = "video/hevc",
        audioCodec = null, hasAudio = true, isHdr = false, subtitleTrackCount = 0,
        dateAddedMs = now - addedDaysAgo * day, dateModifiedMs = null, dateTakenMs = null, bitrate = null,
        positionMs = position, watchCount = watchCount, lastWatchedMs = watchedDaysAgo?.let { now - it * day },
        completed = completed, favorite = favorite,
    )

    @Test
    fun allAndAnyCombineRules() {
        val vids = listOf(video(1, minutes = 3, favorite = true), video(2, minutes = 90), video(3, minutes = 3))
        val short = SmartRule(SmartRuleKind.SHORTER_THAN, number = 5)
        val fav = SmartRule(SmartRuleKind.FAVORITE)
        val all = SmartPlaylist("a", "a", SmartMatch.ALL, listOf(short, fav))
        val any = SmartPlaylist("b", "b", SmartMatch.ANY, listOf(short, fav), sort = SortOrder(SortField.TITLE, false))
        assertEquals(listOf(1L), SmartPlaylists.evaluate(vids, all, now).map { it.id })
        assertEquals(listOf(1L, 3L), SmartPlaylists.evaluate(vids, any, now).map { it.id })
    }

    @Test
    fun negationAndUnknownDuration() {
        val vids = listOf(video(1, minutes = null), video(2, minutes = 120))
        val notLong = SmartPlaylist("n", "n", rules = listOf(SmartRule(SmartRuleKind.LONGER_THAN, number = 60, negate = true)))
        // Unknown length doesn't count as long, so "not longer than" takes it.
        assertEquals(listOf(1L), SmartPlaylists.evaluate(vids, notLong, now).map { it.id })
    }

    @Test
    fun watchRulesAndSuggestions() {
        val vids = listOf(
            video(1),
            video(2, position = 5000, watchCount = 1, watchedDaysAgo = 1),
            video(3, completed = true, watchCount = 2, watchedDaysAgo = 400),
        )
        fun suggestion(id: String) = SmartPlaylists.suggestions.first { it.id == id }
        assertEquals(listOf(2L), SmartPlaylists.evaluate(vids, suggestion("continue"), now).map { it.id })
        assertEquals(listOf(1L), SmartPlaylists.evaluate(vids, suggestion("unwatched"), now).map { it.id })
        assertEquals(listOf(3L), SmartPlaylists.evaluate(vids, suggestion("forgotten"), now).map { it.id })
    }

    @Test
    fun limitTakesTheFirstAfterSorting() {
        val vids = (1L..5L).map { video(it, addedDaysAgo = it) }
        val p = SmartPlaylist("l", "l", sort = SortOrder(SortField.DATE_ADDED, true), limit = 2)
        assertEquals(listOf(1L, 2L), SmartPlaylists.evaluate(vids, p, now).map { it.id })
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val list = listOf(
            SmartPlaylist(
                "x|1", "Kids, 50% | new;\nshows", SmartMatch.ANY,
                listOf(SmartRule(SmartRuleKind.FOLDER_IS, "A,B;C|D%"), SmartRule(SmartRuleKind.ADDED_WITHIN, number = 14, negate = true)),
                SortOrder(SortField.DURATION, false), limit = 25,
            ),
            SmartPlaylist("empty", "Everything"),
        )
        assertEquals(list, SmartPlaylists.decode(SmartPlaylists.encode(list)))
        assertEquals(emptyList(), SmartPlaylists.decode("junk\nv2|a"))
    }
}
