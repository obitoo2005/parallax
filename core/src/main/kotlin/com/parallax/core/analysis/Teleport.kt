package com.parallax.core.analysis

import com.parallax.core.subtitle.SubtitleCue

/** What a Video Teleport search asks for. Only kinds backed by Parallax's own index exist here. */
sealed interface TeleportQuery {
    data object Silence : TeleportQuery
    data object Loud : TeleportQuery
    data object Motion : TeleportQuery
    data object SceneChanges : TeleportQuery
    data class Color(val color: ColorName) : TeleportQuery
    /** Words spoken in dialogue, searched in the subtitle files Parallax has for each video. */
    data class Words(val text: String) : TeleportQuery
    /** Asked for something the index cannot answer, such as objects in the picture. */
    data class Unsupported(val text: String) : TeleportQuery
}

enum class TeleportReason { SILENCE, LOUD, MOTION, SCENE_CHANGE, COLOR, WORDS }

data class TeleportHit(
    val videoId: Long,
    val startMs: Long,
    val endMs: Long,
    val reason: TeleportReason,
    /** 0..1 ranking value; for LOUD the dBFS level is in [detail]. */
    val score: Float,
    /** The matched subtitle line, the color name or the loudness, depending on [reason]. */
    val detail: String? = null,
)

object TeleportParser {
    private val colorWords = mapOf(
        "red" to ColorName.RED, "orange" to ColorName.ORANGE, "yellow" to ColorName.YELLOW,
        "green" to ColorName.GREEN, "cyan" to ColorName.CYAN, "teal" to ColorName.CYAN,
        "blue" to ColorName.BLUE, "purple" to ColorName.PURPLE, "violet" to ColorName.PURPLE,
        "pink" to ColorName.PINK, "dark" to ColorName.DARK, "black" to ColorName.DARK, "night" to ColorName.DARK,
        "bright" to ColorName.BRIGHT, "white" to ColorName.BRIGHT, "gray" to ColorName.GRAY, "grey" to ColorName.GRAY,
    )

    fun parse(raw: String): TeleportQuery? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        Regex("[\"“”']([^\"“”']{2,})[\"“”']").find(text)?.let { return TeleportQuery.Words(it.groupValues[1].trim()) }
        val t = text.lowercase()
        Regex("\\b(says?|said|mentions?|mentioned|talks? about|word|words|line)\\b\\s+(.+)$").find(t)?.let {
            val words = it.groupValues[2].replace(Regex("^(the word |the name |my name |that )"), "").trim()
            if (words.isNotEmpty()) return TeleportQuery.Words(words)
        }
        return when {
            Regex("\\b(silen(t|ce)|quiet|no (dialogue|sound|audio|talking)|mute)\\b").containsMatchIn(t) -> TeleportQuery.Silence
            Regex("\\b(loud(est)?|noisy|noisiest|shout|peak)\\b").containsMatchIn(t) -> TeleportQuery.Loud
            Regex("\\b(scene (change|cut)s?|cuts?|new scenes?)\\b").containsMatchIn(t) -> TeleportQuery.SceneChanges
            Regex("\\b(motion|movement|moving|action|fast|busy|shaky)\\b").containsMatchIn(t) -> TeleportQuery.Motion
            else -> colorWords.entries.firstOrNull { Regex("\\b${it.key}\\b").containsMatchIn(t) }?.let { TeleportQuery.Color(it.value) }
                ?: TeleportQuery.Unsupported(text)
        }
    }
}

object Teleport {

    fun search(videoId: Long, analysis: VideoAnalysis?, cues: List<SubtitleCue>?, query: TeleportQuery): List<TeleportHit> = when (query) {
        is TeleportQuery.Words -> {
            val needle = query.text.lowercase()
            cues.orEmpty().filter { it.text.lowercase().contains(needle) }
                .map { TeleportHit(videoId, it.startMs, it.endMs, TeleportReason.WORDS, 1f, it.text.replace('\n', ' ')) }
        }
        TeleportQuery.Silence -> analysis?.let { a ->
            Analysis.silences(a, minMs = 3_000).map { TeleportHit(videoId, it.startMs, it.endMs, TeleportReason.SILENCE, (it.lengthMs / 60_000f).coerceIn(0.05f, 1f)) }
        }.orEmpty()
        TeleportQuery.Loud -> analysis?.let { a ->
            Analysis.loudest(a, count = 3).map { (t, db) ->
                TeleportHit(videoId, t, t + a.audioWindowMs, TeleportReason.LOUD, ((db + 60f) / 60f).coerceIn(0f, 1f), "%.0f dBFS".format(java.util.Locale.ROOT, db))
            }
        }.orEmpty()
        TeleportQuery.Motion -> analysis?.let { a ->
            val m = Analysis.motion(a.frames)
            val step = if (a.frames.size > 1) a.frames[1].timeMs - a.frames[0].timeMs else 1_000L
            m.filter { it.level >= 0.35f }.sortedByDescending { it.level }.take(3)
                .map { TeleportHit(videoId, (it.timeMs - step).coerceAtLeast(0), it.timeMs + step, TeleportReason.MOTION, it.level) }
        }.orEmpty()
        TeleportQuery.SceneChanges -> analysis?.let { a ->
            Analysis.scenes(a).drop(1).map { TeleportHit(videoId, it.startMs, it.endMs, TeleportReason.SCENE_CHANGE, 0.5f) }
        }.orEmpty()
        is TeleportQuery.Color -> analysis?.let { a ->
            Analysis.colorSpans(a, query.color).map {
                TeleportHit(videoId, it.startMs, it.endMs, TeleportReason.COLOR, (it.lengthMs / 30_000f).coerceIn(0.05f, 1f), query.color.name)
            }
        }.orEmpty()
        is TeleportQuery.Unsupported -> emptyList()
    }
}
