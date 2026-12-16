package com.parallax.core.command

import com.parallax.core.model.Orientation
import com.parallax.core.model.WatchState
import com.parallax.core.query.LibraryFilter
import com.parallax.core.query.LongRange
import com.parallax.core.query.SortField
import com.parallax.core.query.SortOrder

/** Things the command palette can do. Each one maps to a real action in the app. */
sealed interface Command {
    /** Play the first video of [query] after filtering and sorting. */
    data class PlayFirst(val filter: LibraryFilter, val sort: SortOrder, val description: String) : Command
    /** Resume the most recently watched unfinished video, optionally limited to a day window. */
    data class Resume(val watchedSinceMs: Long?, val watchedBeforeMs: Long?) : Command
    data object SurpriseMe : Command
    data class ShowLibrary(val filter: LibraryFilter, val sort: SortOrder?, val description: String) : Command
    data class Navigate(val destination: Destination) : Command
    data class SetControlMode(val mode: ControlModeName) : Command
    data class SetTheme(val themeKey: String) : Command
    data object Rescan : Command
    data class OpenStudioTool(val tool: StudioToolName) : Command
    data class Unknown(val text: String) : Command
}

enum class Destination { DISCOVER, LIBRARY, MOMENTS, STUDIO, SPACE, DEVICE_CAPABILITIES }
enum class ControlModeName { MINIMAL, CINEMA, PRECISION, STANDARD }
enum class StudioToolName { EXTRACT_AUDIO, TRIM, CONTACT_SHEET }

/**
 * Deterministic natural-language-ish command parser. It never guesses beyond the words it
 * recognises: anything it cannot map becomes [Command.Unknown], which the UI can fall back to
 * a plain name search for.
 */
class CommandParser(
    /** Theme keys the app knows, lowercase, for "theme <name>" commands. */
    private val themeKeys: Map<String, String> = emptyMap(),
) {
    private val dayMs = 24L * 60 * 60 * 1000

    fun parse(raw: String, nowMs: Long, startOfTodayMs: Long): Command {
        val text = normalise(raw)
        if (text.isBlank()) return Command.Unknown(raw)

        // Navigation and settings first: these are short, fixed phrases.
        navigation(text)?.let { return it }
        controlMode(text)?.let { return it }
        theme(text)?.let { return it }
        if (text.matches(Regex("(re ?scan|refresh|reindex|re index)( (the )?(library|videos|media))?"))) return Command.Rescan
        if (text.contains("surprise") || text.contains("random video") || text.matches(Regex("(play )?(something )?random"))) {
            return Command.SurpriseMe
        }
        studioTool(text)?.let { return it }

        if (text.startsWith("resume") || text.startsWith("continue")) {
            return when {
                text.contains("yesterday") -> Command.Resume(startOfTodayMs - dayMs, startOfTodayMs)
                text.contains("today") -> Command.Resume(startOfTodayMs, null)
                text.contains("this week") || text.contains("last week") -> Command.Resume(nowMs - 7 * dayMs, null)
                else -> Command.Resume(null, null)
            }
        }

        val (filter, filterWords) = filterFrom(text, nowMs, startOfTodayMs)
        val superlative = superlative(text)

        val wantsPlay = Regex("^(play|watch|open|start)\\b").containsMatchIn(text)
        if (wantsPlay && superlative != null) {
            return Command.PlayFirst(filter, superlative.first, superlative.second)
        }
        if (wantsPlay && filterWords.isNotEmpty()) {
            return Command.PlayFirst(filter, SortOrder(SortField.DATE_ADDED, true), filterWords.joinToString(", "))
        }
        if (superlative != null) {
            return Command.PlayFirst(filter, superlative.first, superlative.second)
        }
        if (Regex("^(show|list|find|search|filter|display|get)\\b").containsMatchIn(text) || filterWords.isNotEmpty()) {
            val withText = if (filterWords.isEmpty()) {
                val term = searchTerm(text)
                if (term.isBlank()) return Command.Unknown(raw)
                filter.copy(text = term)
            } else filter
            val desc = if (filterWords.isEmpty()) "Name contains \"${withText.text}\"" else filterWords.joinToString(", ")
            return Command.ShowLibrary(withText, null, desc)
        }
        return Command.Unknown(raw)
    }

    private fun normalise(raw: String): String {
        var t = raw.lowercase().trim().replace(Regex("[?!.,]"), " ")
        NUMBER_WORDS.forEach { (word, n) -> t = t.replace(Regex("\\b$word\\b"), n.toString()) }
        t = t.replace(Regex("\\b(please|me|my|the|a|an|all)\\b"), " ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    private fun navigation(t: String): Command? {
        val m = Regex("^(go to|open|show|goto)? ?(discover|home|library|gallery|moments|bookmarks|studio|space|settings|preferences|device capabilities|decoders|codecs)( page| screen| tab)?$").find(t)
            ?: return null
        val dest = when (m.groupValues[2]) {
            "discover", "home" -> Destination.DISCOVER
            "library", "gallery" -> Destination.LIBRARY
            "moments", "bookmarks" -> Destination.MOMENTS
            "studio" -> Destination.STUDIO
            "device capabilities", "decoders", "codecs" -> Destination.DEVICE_CAPABILITIES
            else -> Destination.SPACE
        }
        return Command.Navigate(dest)
    }

    private fun controlMode(t: String): Command? {
        val m = Regex("^(enable|use|switch to|turn on|set)? ?(cinema|minimal|precision|standard|normal) (mode|controls|player)$").find(t)
            ?: return null
        val mode = when (m.groupValues[2]) {
            "cinema" -> ControlModeName.CINEMA
            "minimal" -> ControlModeName.MINIMAL
            "precision" -> ControlModeName.PRECISION
            else -> ControlModeName.STANDARD
        }
        return Command.SetControlMode(mode)
    }

    private fun theme(t: String): Command? {
        val m = Regex("^(use|set|switch to|apply|enable)? ?(.+?) theme$").find(t)
            ?: Regex("^theme (.+)$").find(t)?.let { r -> return themeKeys[r.groupValues[1].trim()]?.let { Command.SetTheme(it) } }
            ?: return null
        return themeKeys[m.groupValues[2].trim()]?.let { Command.SetTheme(it) }
    }

    private fun studioTool(t: String): Command? = when {
        Regex("\\b(extract|rip|save|export) (audio|sound|music)\\b").containsMatchIn(t) -> Command.OpenStudioTool(StudioToolName.EXTRACT_AUDIO)
        Regex("\\b(trim|cut|clip)\\b").containsMatchIn(t) -> Command.OpenStudioTool(StudioToolName.TRIM)
        t.contains("contact sheet") -> Command.OpenStudioTool(StudioToolName.CONTACT_SHEET)
        else -> null
    }

    private fun superlative(t: String): Pair<SortOrder, String>? = when {
        Regex("\\b(newest|latest|most recent|recent)\\b").containsMatchIn(t) && !t.contains("watched") ->
            SortOrder(SortField.DATE_ADDED, true) to "Newest"
        Regex("\\boldest\\b").containsMatchIn(t) -> SortOrder(SortField.DATE_TAKEN, false) to "Oldest"
        Regex("\\b(largest|biggest|heaviest)\\b").containsMatchIn(t) -> SortOrder(SortField.SIZE, true) to "Largest file"
        Regex("\\bsmallest\\b").containsMatchIn(t) -> SortOrder(SortField.SIZE, false) to "Smallest file"
        Regex("\\blongest\\b").containsMatchIn(t) -> SortOrder(SortField.DURATION, true) to "Longest"
        Regex("\\bshortest\\b").containsMatchIn(t) -> SortOrder(SortField.DURATION, false) to "Shortest"
        Regex("\\b(most watched|most played|most replayed)\\b").containsMatchIn(t) -> SortOrder(SortField.WATCH_COUNT, true) to "Most watched"
        Regex("\\b(highest resolution|sharpest)\\b").containsMatchIn(t) -> SortOrder(SortField.RESOLUTION, true) to "Highest resolution"
        else -> null
    }

    /** Returns the filter plus human-readable descriptions of each part recognised. */
    private fun filterFrom(t: String, nowMs: Long, startOfTodayMs: Long): Pair<LibraryFilter, List<String>> {
        var f = LibraryFilter()
        val words = mutableListOf<String>()

        when {
            Regex("\\b(unwatched|not watched|never (opened|watched|played)|new to me)\\b").containsMatchIn(t) -> {
                f = f.copy(watchStates = setOf(WatchState.UNWATCHED)); words += "Unwatched"
            }
            Regex("\\b(unfinished|in progress|partially watched|half watched|started)\\b").containsMatchIn(t) -> {
                f = f.copy(watchStates = setOf(WatchState.IN_PROGRESS)); words += "In progress"
            }
            Regex("\\b(watched|finished|completed|seen)\\b").containsMatchIn(t) && !t.contains("recently watched") && !t.contains("most watched") -> {
                f = f.copy(watchStates = setOf(WatchState.WATCHED)); words += "Watched"
            }
        }
        if (Regex("\\b(favou?rites?|starred|liked)\\b").containsMatchIn(t)) { f = f.copy(favoritesOnly = true); words += "Favorites" }
        if (Regex("\\b(portrait|vertical)\\b").containsMatchIn(t)) { f = f.copy(orientations = setOf(Orientation.PORTRAIT)); words += "Portrait" }
        if (Regex("\\b(landscape|horizontal|widescreen)\\b").containsMatchIn(t)) { f = f.copy(orientations = setOf(Orientation.LANDSCAPE)); words += "Landscape" }
        if (Regex("\\bsquare\\b").containsMatchIn(t)) { f = f.copy(orientations = setOf(Orientation.SQUARE)); words += "Square" }
        if (Regex("\\bhdr\\b").containsMatchIn(t)) { f = f.copy(hdr = true); words += "HDR" }
        if (Regex("\\b(4k|2160p|uhd)\\b").containsMatchIn(t)) { f = f.copy(minHeightPixels = 2160); words += "4K" }
        else if (Regex("\\b(1080p|full hd|fhd)\\b").containsMatchIn(t)) { f = f.copy(minHeightPixels = 1080); words += "1080p or higher" }
        else if (Regex("\\b(720p|hd)\\b").containsMatchIn(t)) { f = f.copy(minHeightPixels = 720); words += "720p or higher" }
        Regex("\\b(60|120|240) ?fps\\b").find(t)?.let { f = f.copy(minFrameRate = it.groupValues[1].toFloat()); words += "${it.groupValues[1]} fps or more" }
        if (Regex("\\b(screen ?recordings?|screen ?captures?)\\b").containsMatchIn(t)) { f = f.copy(text = "screen"); words += "Screen recordings" }
        if (Regex("\\bfavou?rite\\b").containsMatchIn(t).not() && Regex("\\b(no audio|silent|without (audio|sound))\\b").containsMatchIn(t)) {
            f = f.copy(hasAudio = false); words += "No audio"
        }
        if (Regex("\\b(with )?subtitles?\\b").containsMatchIn(t)) { f = f.copy(hasSubtitles = true); words += "Has subtitles" }

        // Durations: "longer than 10 minutes", "under 3 min", "at least 1 hour", "between 2 and 5 minutes"
        val unit = "(seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h)"
        Regex("between (\\d+(?:\\.\\d+)?) ?(?:$unit\\b)? ?and (\\d+(?:\\.\\d+)?) ?$unit\\b").find(t)?.let { m ->
            val u2 = m.groupValues[4]
            val u1 = m.groupValues[2].ifBlank { u2 }
            val lo = toMs(m.groupValues[1].toDouble(), u1); val hi = toMs(m.groupValues[3].toDouble(), u2)
            f = f.copy(durationMs = LongRange(lo, hi)); words += "Between ${m.groupValues[1]} and ${m.groupValues[3]} $u2"
        } ?: run {
            Regex("(longer than|more than|over|at least|above|greater than|>) ?(\\d+(?:\\.\\d+)?) ?$unit\\b").find(t)?.let { m ->
                f = f.copy(durationMs = LongRange(min = toMs(m.groupValues[2].toDouble(), m.groupValues[3])))
                words += "Longer than ${m.groupValues[2]} ${m.groupValues[3]}"
            }
            Regex("(shorter than|less than|under|below|at most|<) ?(\\d+(?:\\.\\d+)?) ?$unit\\b").find(t)?.let { m ->
                f = f.copy(durationMs = LongRange(min = f.durationMs.min, max = toMs(m.groupValues[2].toDouble(), m.groupValues[3])))
                words += "Shorter than ${m.groupValues[2]} ${m.groupValues[3]}"
            }
        }
        if (f.durationMs == LongRange()) {
            if (Regex("\\b(short|quick)\\b").containsMatchIn(t)) { f = f.copy(durationMs = LongRange(max = 3 * 60_000L)); words += "Under 3 minutes" }
            if (Regex("\\b(long|long-form|longform)\\b").containsMatchIn(t)) { f = f.copy(durationMs = LongRange(min = 20 * 60_000L)); words += "Over 20 minutes" }
        }

        // Size: "bigger than 1 gb", "under 500 mb"
        val sizeUnit = "(kb|mb|gb)"
        Regex("(bigger than|larger than|over|more than|above) ?(\\d+(?:\\.\\d+)?) ?$sizeUnit\\b").find(t)?.let { m ->
            f = f.copy(sizeBytes = LongRange(min = toBytes(m.groupValues[2].toDouble(), m.groupValues[3])))
            words += "Larger than ${m.groupValues[2]} ${m.groupValues[3].uppercase()}"
        }
        Regex("(smaller than|under|less than|below) ?(\\d+(?:\\.\\d+)?) ?$sizeUnit\\b").find(t)?.let { m ->
            f = f.copy(sizeBytes = LongRange(f.sizeBytes.min, toBytes(m.groupValues[2].toDouble(), m.groupValues[3])))
            words += "Smaller than ${m.groupValues[2]} ${m.groupValues[3].uppercase()}"
        }

        // Dates
        val day = 24L * 60 * 60 * 1000
        when {
            Regex("\\b(recently watched|watched recently)\\b").containsMatchIn(t) -> {
                f = f.copy(recentlyWatchedWithinMs = 7 * day); words += "Watched in the last 7 days"
            }
            Regex("\\b(recently added|added recently|new videos)\\b").containsMatchIn(t) -> {
                f = f.copy(recentlyAddedWithinMs = 7 * day); words += "Added in the last 7 days"
            }
            Regex("\\b(from|recorded|taken|captured)? ?today\\b").containsMatchIn(t) -> {
                f = f.copy(capturedMs = LongRange(startOfTodayMs, null)); words += "Recorded today"
            }
            Regex("\\byesterday\\b").containsMatchIn(t) -> {
                f = f.copy(capturedMs = LongRange(startOfTodayMs - day, startOfTodayMs - 1)); words += "Recorded yesterday"
            }
            Regex("\\bthis week\\b").containsMatchIn(t) -> {
                f = f.copy(capturedMs = LongRange(nowMs - 7 * day, null)); words += "Recorded in the last 7 days"
            }
            Regex("\\bthis month\\b").containsMatchIn(t) -> {
                f = f.copy(capturedMs = LongRange(nowMs - 30 * day, null)); words += "Recorded in the last 30 days"
            }
            Regex("\\bthis year\\b").containsMatchIn(t) -> {
                f = f.copy(capturedMs = LongRange(nowMs - 365 * day, null)); words += "Recorded in the last year"
            }
        }
        return f to words
    }

    private fun searchTerm(t: String): String =
        t.replace(Regex("^(show|list|find|search|filter|display|get)( for)?\\b"), "")
            .replace(Regex("\\b(videos?|clips?|movies?|recordings?|files?|with|named|called|containing|of)\\b"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private fun toMs(value: Double, unit: String): Long = when {
        unit.startsWith("h") -> (value * 3_600_000).toLong()
        unit.startsWith("s") -> (value * 1_000).toLong()
        else -> (value * 60_000).toLong()
    }

    private fun toBytes(value: Double, unit: String): Long = when (unit) {
        "gb" -> (value * 1024 * 1024 * 1024).toLong()
        "mb" -> (value * 1024 * 1024).toLong()
        else -> (value * 1024).toLong()
    }

    companion object {
        private val NUMBER_WORDS = listOf(
            "forty five" to 45, "twenty" to 20, "nineteen" to 19, "eighteen" to 18, "seventeen" to 17, "sixteen" to 16,
            "fifteen" to 15, "fourteen" to 14, "thirteen" to 13, "twelve" to 12, "eleven" to 11,
            "ten" to 10, "nine" to 9, "eight" to 8, "seven" to 7, "six" to 6, "five" to 5,
            "four" to 4, "three" to 3, "two" to 2, "one" to 1, "thirty" to 30, "forty" to 40,
            "sixty" to 60, "ninety" to 90,
        )
    }
}
