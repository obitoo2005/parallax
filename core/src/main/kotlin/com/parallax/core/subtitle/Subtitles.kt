package com.parallax.core.subtitle

data class SubtitleCue(val index: Int, val startMs: Long, val endMs: Long, val text: String) {
    /** Text with styling tags removed, for search and the dialogue navigator. */
    val plainText: String by lazy { stripTags(text) }
}

enum class SubtitleFormat { SRT, WEBVTT, ASS, UNKNOWN }

/**
 * Parsers for the text subtitle formats PARALLAX reads itself (for search, the Dialogue
 * Navigator and editing). Playback rendering is done by Media3, which also handles TTML and
 * embedded tracks.
 */
object SubtitleParser {

    fun detect(fileName: String?, content: String): SubtitleFormat {
        val name = fileName?.lowercase().orEmpty()
        val head = content.trimStart('﻿').trimStart().take(64)
        return when {
            name.endsWith(".vtt") || head.startsWith("WEBVTT") -> SubtitleFormat.WEBVTT
            name.endsWith(".ass") || name.endsWith(".ssa") || head.startsWith("[Script Info]") -> SubtitleFormat.ASS
            name.endsWith(".srt") || Regex("^\\d+\\s*\\r?\\n\\d{1,2}:\\d{2}").containsMatchIn(head) -> SubtitleFormat.SRT
            else -> SubtitleFormat.UNKNOWN
        }
    }

    fun parse(content: String, format: SubtitleFormat): List<SubtitleCue> = when (format) {
        SubtitleFormat.SRT -> parseSrt(content)
        SubtitleFormat.WEBVTT -> parseVtt(content)
        SubtitleFormat.ASS -> parseAss(content)
        SubtitleFormat.UNKNOWN -> parseSrt(content).ifEmpty { parseVtt(content) }
    }

    private val timing = Regex(
        "((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})\\s*-->\\s*((?:\\d+:)?\\d{1,2}:\\d{2}[.,]\\d{1,3})"
    )

    fun parseSrt(content: String): List<SubtitleCue> = parseBlocks(content.normaliseNewlines())

    fun parseVtt(content: String): List<SubtitleCue> {
        val body = content.normaliseNewlines()
            .split(Regex("\\n{2,}"))
            .filterNot { block ->
                val first = block.trimStart().substringBefore('\n')
                first.startsWith("WEBVTT") || first.startsWith("NOTE") || first.startsWith("STYLE") || first.startsWith("REGION")
            }
            .joinToString("\n\n")
        return parseBlocks(body)
    }

    private fun parseBlocks(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (block in text.split(Regex("\\n{2,}"))) {
            val lines = block.lines().dropWhile { it.isBlank() }
            val timingLine = lines.indexOfFirst { timing.containsMatchIn(it) }
            if (timingLine < 0) continue
            val m = timing.find(lines[timingLine]) ?: continue
            val start = parseTimestamp(m.groupValues[1]) ?: continue
            val end = parseTimestamp(m.groupValues[2]) ?: continue
            val body = lines.drop(timingLine + 1).joinToString("\n").trimEnd()
            if (body.isBlank()) continue
            cues += SubtitleCue(cues.size, start, maxOf(start, end), body)
        }
        return cues.sortedBy { it.startMs }.mapIndexed { i, c -> c.copy(index = i) }
    }

    fun parseAss(content: String): List<SubtitleCue> {
        val lines = content.normaliseNewlines().lines()
        var format: List<String>? = null
        var inEvents = false
        val cues = mutableListOf<SubtitleCue>()
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("[")) { inEvents = t.equals("[Events]", ignoreCase = true); continue }
            if (!inEvents) continue
            if (t.startsWith("Format:", ignoreCase = true)) {
                format = t.substringAfter(':').split(',').map { it.trim().lowercase() }
                continue
            }
            if (!t.startsWith("Dialogue:", ignoreCase = true)) continue
            val fields = format ?: listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
            val parts = t.substringAfter(':').split(',', limit = fields.size)
            if (parts.size < fields.size) continue
            val start = parseTimestamp(parts[fields.indexOf("start")].trim()) ?: continue
            val end = parseTimestamp(parts[fields.indexOf("end")].trim()) ?: continue
            val raw = parts[fields.indexOf("text")]
            val text = raw.replace(Regex("\\{[^}]*\\}"), "").replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").trim()
            if (text.isNotEmpty()) cues += SubtitleCue(0, start, end, text)
        }
        return cues.sortedBy { it.startMs }.mapIndexed { i, c -> c.copy(index = i) }
    }

    /** Accepts HH:MM:SS,mmm / MM:SS.mmm / H:MM:SS.cc (ASS centiseconds). */
    fun parseTimestamp(s: String): Long? {
        val m = Regex("^(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})$").find(s.trim()) ?: return null
        val h = m.groupValues[1].ifEmpty { "0" }.toLong()
        val min = m.groupValues[2].toLong()
        val sec = m.groupValues[3].toLong()
        val fracStr = m.groupValues[4]
        val frac = when (fracStr.length) {
            1 -> fracStr.toLong() * 100
            2 -> fracStr.toLong() * 10
            else -> fracStr.toLong()
        }
        return ((h * 60 + min) * 60 + sec) * 1000 + frac
    }
}

object SubtitleTools {

    /** Index of the cue showing at [positionMs], or null. Cues must be sorted by start time. */
    fun activeIndex(cues: List<SubtitleCue>, positionMs: Long): Int? {
        var lo = 0
        var hi = cues.lastIndex
        var candidate = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].startMs <= positionMs) { candidate = mid; lo = mid + 1 } else hi = mid - 1
        }
        if (candidate < 0) return null
        // Overlapping cues: walk back to the earliest one still on screen.
        var i = candidate
        while (i >= 0 && cues[i].endMs < positionMs) i--
        return if (i >= 0 && cues[i].startMs <= positionMs && positionMs <= cues[i].endMs) i else null
    }

    /** The cue at or after [positionMs] (for "next line") or the last one before it ("previous"). */
    fun nextIndex(cues: List<SubtitleCue>, positionMs: Long): Int? =
        cues.indexOfFirst { it.startMs > positionMs + 50 }.takeIf { it >= 0 }

    fun previousIndex(cues: List<SubtitleCue>, positionMs: Long): Int? {
        val current = activeIndex(cues, positionMs)
        val before = cues.indexOfLast { it.startMs < positionMs - 50 }
        return when {
            current != null && current > 0 -> current - 1
            current != null -> null
            before >= 0 -> before
            else -> null
        }
    }

    fun search(cues: List<SubtitleCue>, query: String): List<SubtitleCue> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return cues
        return cues.filter { it.plainText.lowercase().contains(q) }
    }

    /** Shift every cue by [offsetMs]; negative times clamp to zero. */
    fun shift(cues: List<SubtitleCue>, offsetMs: Long): List<SubtitleCue> =
        cues.map { c -> c.copy(startMs = (c.startMs + offsetMs).coerceAtLeast(0), endMs = (c.endMs + offsetMs).coerceAtLeast(0)) }

    /**
     * Linear speed correction: maps two reference points (a cue's current time -> the time it
     * should appear) and stretches every cue accordingly. Fixes frame-rate mismatches.
     */
    fun retime(cues: List<SubtitleCue>, fromA: Long, toA: Long, fromB: Long, toB: Long): List<SubtitleCue> {
        require(fromA != fromB) { "Reference points must differ" }
        val scale = (toB - toA).toDouble() / (fromB - fromA)
        fun map(t: Long) = (toA + (t - fromA) * scale).toLong().coerceAtLeast(0)
        return cues.map { it.copy(startMs = map(it.startMs), endMs = map(it.endMs)) }
    }

    /**
     * Speed correction then delay: every time t becomes t * [factor] + [delayMs]. A factor of
     * 23.976 / 25 fits subtitles timed for a 25 fps release to a 23.976 fps video. Cues that end
     * before zero are dropped.
     */
    fun adjust(cues: List<SubtitleCue>, delayMs: Long, factor: Double = 1.0): List<SubtitleCue> {
        if (delayMs == 0L && factor == 1.0) return cues
        val f = if (factor.isFinite() && factor > 0) factor else 1.0
        return cues.mapNotNull { c ->
            val end = (c.endMs * f).toLong() + delayMs
            if (end <= 0) null
            else c.copy(startMs = ((c.startMs * f).toLong() + delayMs).coerceAtLeast(0), endMs = end)
        }.sortedBy { it.startMs }
    }

    /** Every cue on screen at [positionMs], in start order. */
    fun activeCues(cues: List<SubtitleCue>, positionMs: Long): List<SubtitleCue> {
        // Cues are sorted by start; anything starting after the position can stop the scan.
        val out = ArrayList<SubtitleCue>(2)
        for (c in cues) {
            if (c.startMs > positionMs) break
            if (positionMs < c.endMs) out += c
        }
        return out
    }

    fun toSrt(cues: List<SubtitleCue>): String = buildString {
        cues.forEachIndexed { i, c ->
            append(i + 1).append('\n')
            append(formatSrtTime(c.startMs)).append(" --> ").append(formatSrtTime(c.endMs)).append('\n')
            append(c.text).append("\n\n")
        }
    }

    fun toVtt(cues: List<SubtitleCue>): String = buildString {
        append("WEBVTT\n\n")
        cues.forEach { c ->
            append(formatSrtTime(c.startMs).replace(',', '.')).append(" --> ")
            append(formatSrtTime(c.endMs).replace(',', '.')).append('\n')
            append(c.text).append("\n\n")
        }
    }

    fun formatSrtTime(ms: Long): String {
        val h = ms / 3_600_000
        val m = (ms / 60_000) % 60
        val s = (ms / 1000) % 60
        val f = ms % 1000
        return "%02d:%02d:%02d,%03d".format(h, m, s, f)
    }
}

internal fun String.normaliseNewlines(): String = replace("\r\n", "\n").replace('\r', '\n').trimStart('﻿')

internal fun stripTags(s: String): String =
    s.replace(Regex("<[^>]+>"), "").replace(Regex("\\{[^}]*\\}"), "").replace(Regex("\\s+"), " ").trim()
