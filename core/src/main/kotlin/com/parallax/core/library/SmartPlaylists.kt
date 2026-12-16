package com.parallax.core.library

import com.parallax.core.model.VideoFacts
import com.parallax.core.model.WatchState
import com.parallax.core.query.LibraryQueryEngine
import com.parallax.core.query.SortField
import com.parallax.core.query.SortOrder

/** What a rule looks at. Some take a word ([text]), some a number ([unit] says what it counts). */
enum class SmartRuleKind(val text: Boolean = false, val unit: SmartUnit? = null) {
    TITLE_CONTAINS(text = true),
    FOLDER_IS(text = true),
    CODEC_IS(text = true),
    LONGER_THAN(unit = SmartUnit.MINUTES),
    SHORTER_THAN(unit = SmartUnit.MINUTES),
    ADDED_WITHIN(unit = SmartUnit.DAYS),
    WATCHED_WITHIN(unit = SmartUnit.DAYS),
    NOT_WATCHED_FOR(unit = SmartUnit.DAYS),
    WATCHED_TIMES_AT_LEAST(unit = SmartUnit.TIMES),
    HEIGHT_AT_LEAST(unit = SmartUnit.PIXELS),
    UNWATCHED,
    IN_PROGRESS,
    FINISHED,
    FAVORITE,
    HDR,
    HAS_SUBTITLES,
}

enum class SmartUnit { MINUTES, DAYS, TIMES, PIXELS }

/** One condition. [negate] turns "is" into "is not". */
data class SmartRule(
    val kind: SmartRuleKind,
    val text: String = "",
    val number: Long = 0,
    val negate: Boolean = false,
)

enum class SmartMatch { ALL, ANY }

/**
 * A playlist defined by rules instead of a fixed list: it is worked out again from the library
 * every time it is shown, so new and changed videos join or leave by themselves.
 */
data class SmartPlaylist(
    val id: String,
    val name: String,
    val match: SmartMatch = SmartMatch.ALL,
    val rules: List<SmartRule> = emptyList(),
    val sort: SortOrder = SortOrder(),
    /** At most this many videos, after sorting; null for no limit. */
    val limit: Int? = null,
)

object SmartPlaylists {
    private const val DAY_MS = 86_400_000L
    private const val MINUTE_MS = 60_000L

    fun matches(v: VideoFacts, r: SmartRule, nowMs: Long): Boolean {
        val result = when (r.kind) {
            SmartRuleKind.TITLE_CONTAINS -> r.text.isNotBlank() && v.title.contains(r.text.trim(), ignoreCase = true)
            SmartRuleKind.FOLDER_IS -> r.text.isNotBlank() && v.folder.orEmpty().equals(r.text.trim(), ignoreCase = true)
            SmartRuleKind.CODEC_IS -> r.text.isNotBlank() && v.videoCodec.orEmpty().contains(r.text.trim(), ignoreCase = true)
            SmartRuleKind.LONGER_THAN -> v.durationMs?.let { it > r.number * MINUTE_MS } ?: false
            SmartRuleKind.SHORTER_THAN -> v.durationMs?.let { it < r.number * MINUTE_MS } ?: false
            SmartRuleKind.ADDED_WITHIN -> nowMs - v.dateAddedMs <= r.number * DAY_MS
            SmartRuleKind.WATCHED_WITHIN -> v.lastWatchedMs?.let { nowMs - it <= r.number * DAY_MS } ?: false
            SmartRuleKind.NOT_WATCHED_FOR -> v.lastWatchedMs?.let { nowMs - it > r.number * DAY_MS } ?: true
            SmartRuleKind.WATCHED_TIMES_AT_LEAST -> v.watchCount >= r.number
            SmartRuleKind.HEIGHT_AT_LEAST -> listOfNotNull(v.width, v.height).minOrNull()?.let { it >= r.number } ?: false
            SmartRuleKind.UNWATCHED -> v.watchState == WatchState.UNWATCHED
            SmartRuleKind.IN_PROGRESS -> v.watchState == WatchState.IN_PROGRESS
            SmartRuleKind.FINISHED -> v.watchState == WatchState.WATCHED
            SmartRuleKind.FAVORITE -> v.favorite
            SmartRuleKind.HDR -> v.isHdr == true
            SmartRuleKind.HAS_SUBTITLES -> (v.subtitleTrackCount ?: 0) > 0
        }
        return result != r.negate
    }

    fun matches(v: VideoFacts, p: SmartPlaylist, nowMs: Long): Boolean = when {
        p.rules.isEmpty() -> true
        p.match == SmartMatch.ALL -> p.rules.all { matches(v, it, nowMs) }
        else -> p.rules.any { matches(v, it, nowMs) }
    }

    fun evaluate(videos: List<VideoFacts>, p: SmartPlaylist, nowMs: Long): List<VideoFacts> {
        val sorted = LibraryQueryEngine.sort(videos.filter { matches(it, p, nowMs) }, p.sort)
        return p.limit?.takeIf { it > 0 }?.let { sorted.take(it) } ?: sorted
    }

    /** Ready-made rule sets offered as suggestions; the app gives them names in the user's language. */
    val suggestions: List<SmartPlaylist> = listOf(
        SmartPlaylist("continue", "Continue watching", rules = listOf(SmartRule(SmartRuleKind.IN_PROGRESS)), sort = SortOrder(SortField.LAST_WATCHED, true)),
        SmartPlaylist("unwatched", "Not started", rules = listOf(SmartRule(SmartRuleKind.UNWATCHED)), sort = SortOrder(SortField.DATE_ADDED, true)),
        SmartPlaylist("favorites", "Favourites", rules = listOf(SmartRule(SmartRuleKind.FAVORITE)), sort = SortOrder(SortField.TITLE, false)),
        SmartPlaylist("short", "Under 5 minutes", rules = listOf(SmartRule(SmartRuleKind.SHORTER_THAN, number = 5)), sort = SortOrder(SortField.DATE_ADDED, true)),
        SmartPlaylist("long", "Over an hour", rules = listOf(SmartRule(SmartRuleKind.LONGER_THAN, number = 60)), sort = SortOrder(SortField.DURATION, true)),
        SmartPlaylist("week", "Added this week", rules = listOf(SmartRule(SmartRuleKind.ADDED_WITHIN, number = 7)), sort = SortOrder(SortField.DATE_ADDED, true)),
        SmartPlaylist("forgotten", "Not watched in 6 months", rules = listOf(SmartRule(SmartRuleKind.WATCHED_TIMES_AT_LEAST, number = 1), SmartRule(SmartRuleKind.NOT_WATCHED_FOR, number = 180)), sort = SortOrder(SortField.LAST_WATCHED, false)),
        SmartPlaylist("hdr", "HDR videos", rules = listOf(SmartRule(SmartRuleKind.HDR)), sort = SortOrder(SortField.DATE_ADDED, true)),
    )

    // A small text format for storage: one playlist per line, fields split by '|', rules by ';',
    // rule parts by ','. Those characters, '%' and line breaks are escaped in text.

    fun encode(list: List<SmartPlaylist>): String = list.joinToString("\n") { p ->
        listOf(
            "v1", esc(p.id), esc(p.name), p.match.name, p.sort.field.name, if (p.sort.descending) "d" else "a",
            p.limit?.toString().orEmpty(),
            p.rules.joinToString(";") { r -> listOf(r.kind.name, esc(r.text), r.number.toString(), if (r.negate) "1" else "0").joinToString(",") },
        ).joinToString("|")
    }

    /** Reads what [encode] wrote. Lines or rules it doesn't understand are skipped, not fatal. */
    fun decode(text: String): List<SmartPlaylist> = text.lineSequence().mapNotNull { line ->
        val f = line.split('|')
        if (f.size < 8 || f[0] != "v1") return@mapNotNull null
        val rules = if (f[7].isEmpty()) emptyList() else f[7].split(';').mapNotNull { part ->
            val r = part.split(',')
            if (r.size < 4) return@mapNotNull null
            val kind = runCatching { SmartRuleKind.valueOf(r[0]) }.getOrNull() ?: return@mapNotNull null
            SmartRule(kind, unesc(r[1]), r[2].toLongOrNull() ?: 0, r[3] == "1")
        }
        SmartPlaylist(
            id = unesc(f[1]),
            name = unesc(f[2]),
            match = runCatching { SmartMatch.valueOf(f[3]) }.getOrDefault(SmartMatch.ALL),
            rules = rules,
            sort = SortOrder(runCatching { SortField.valueOf(f[4]) }.getOrDefault(SortField.DATE_ADDED), f[5] != "a"),
            limit = f[6].toIntOrNull(),
        )
    }.toList()

    private fun esc(s: String) = buildString {
        for (c in s) when (c) {
            '%' -> append("%25"); '|' -> append("%7C"); ';' -> append("%3B"); ',' -> append("%2C")
            '\n' -> append("%0A"); '\r' -> append("%0D")
            else -> append(c)
        }
    }

    private fun unesc(s: String): String {
        if ('%' !in s) return s
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val code = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (code != null) { out.append(code.toChar()); i += 3; continue }
            }
            out.append(c); i++
        }
        return out.toString()
    }
}
