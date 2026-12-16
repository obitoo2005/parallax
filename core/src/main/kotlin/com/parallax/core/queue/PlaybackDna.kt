package com.parallax.core.queue

import com.parallax.core.model.Orientation
import com.parallax.core.model.VideoFacts

/** Which videos a Playback DNA rule applies to. */
sealed interface DnaMatch {
    data class Folder(val name: String) : DnaMatch
    data class OrientationIs(val orientation: Orientation) : DnaMatch
    data class LongerThan(val ms: Long) : DnaMatch
    data class ShorterThan(val ms: Long) : DnaMatch
    data class NameContains(val text: String) : DnaMatch

    fun matches(v: VideoFacts): Boolean = when (this) {
        is Folder -> v.folder.equals(name, ignoreCase = true)
        is OrientationIs -> v.orientation == orientation
        is LongerThan -> (v.durationMs ?: return false) > ms
        is ShorterThan -> (v.durationMs ?: return false) < ms
        is NameContains -> v.title.contains(text, ignoreCase = true)
    }
}

/** A playback preference for a category of videos. Null fields leave that setting alone. */
data class DnaRule(
    val id: Long,
    val match: DnaMatch,
    val enabled: Boolean = true,
    val speed: Float? = null,
    val subtitlesOn: Boolean? = null,
    val skipSilence: Boolean? = null,
    /** Lock to portrait (true) or landscape (false). */
    val portraitLock: Boolean? = null,
)

data class ResolvedDna(
    val speed: Float? = null,
    val subtitlesOn: Boolean? = null,
    val skipSilence: Boolean? = null,
    val portraitLock: Boolean? = null,
    /** Rule ids that contributed, for "why is this at 1.5×?". */
    val fromRules: List<Long> = emptyList(),
)

object PlaybackDna {
    /**
     * Combines the enabled rules that match [video]. A rule listed later overrides earlier ones field
     * by field. A per-video speed the user saved always wins over a category speed.
     */
    fun resolve(video: VideoFacts, rules: List<DnaRule>, perVideoSpeed: Float?): ResolvedDna {
        var r = ResolvedDna()
        for (rule in rules) {
            if (!rule.enabled || !rule.match.matches(video)) continue
            r = r.copy(
                speed = rule.speed ?: r.speed,
                subtitlesOn = rule.subtitlesOn ?: r.subtitlesOn,
                skipSilence = rule.skipSilence ?: r.skipSilence,
                portraitLock = rule.portraitLock ?: r.portraitLock,
                fromRules = r.fromRules + rule.id,
            )
        }
        return if (perVideoSpeed != null) r.copy(speed = perVideoSpeed) else r
    }
}
