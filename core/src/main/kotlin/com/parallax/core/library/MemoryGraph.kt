package com.parallax.core.library

import com.parallax.core.analysis.GenomeBuilder
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

/** What is known about one video for linking. Every field comes from the file or from the user. */
data class MemoryNode(
    val id: Long,
    /** When the video was recorded, from the file's own metadata; null when the file doesn't say. */
    val recordedMs: Long?,
    val folder: String?,
    val tags: Set<String> = emptySet(),
    val playlists: Set<Long> = emptySet(),
    /** Video Genome descriptor from on-device analysis, when the video has been analysed. */
    val descriptor: FloatArray? = null,
) {
    override fun equals(other: Any?) = other is MemoryNode && other.id == id
    override fun hashCode() = id.hashCode()
}

enum class LinkReason {
    /** Recorded within [MemoryGraph.EVENT_GAP_MS] of each other. A fact from the files. */
    RECORDED_TOGETHER,
    /** Recorded on the same calendar day. A fact from the files. */
    SAME_DAY,
    SAME_FOLDER,
    /** The user gave scenes in both the same tag. */
    SHARED_TAG,
    /** The user put both in the same playlist. */
    SAME_PLAYLIST,
    /** Colour, motion and sound profiles are close. A measured estimate, never a claim about content. */
    SIMILAR_LOOK,
}

/** One piece of evidence. [detail] is the folder or tag name, the minutes apart, or the similarity as a percentage. */
data class Evidence(val reason: LinkReason, val detail: String, val weight: Float) {
    val isEstimate: Boolean get() = reason == LinkReason.SIMILAR_LOOK
}

data class MemoryLink(val from: Long, val to: Long, val evidence: List<Evidence>) {
    val score: Float get() = evidence.sumOf { it.weight.toDouble() }.toFloat()
    /** True when every piece of evidence is an estimate. */
    val estimateOnly: Boolean get() = evidence.all { it.isEstimate }
}

/** Videos recorded close together in time, oldest first. */
data class MemoryEvent(val ids: List<Long>, val startMs: Long, val endMs: Long)

object MemoryGraph {
    const val EVENT_GAP_MS = 3 * 60 * 60 * 1000L
    /** Below this a look-alike isn't offered at all. */
    const val SIMILAR_THRESHOLD = 0.92f

    /** Everything that links [target] to each of [others], strongest first; videos with no evidence are left out. */
    fun related(target: MemoryNode, others: List<MemoryNode>, zone: ZoneId, limit: Int = 24): List<MemoryLink> =
        others.asSequence()
            .filter { it.id != target.id }
            .map { MemoryLink(target.id, it.id, evidence(target, it, zone)) }
            .filter { it.evidence.isNotEmpty() }
            .sortedWith(compareByDescending<MemoryLink> { it.score }.thenBy { it.to })
            .take(limit)
            .toList()

    fun evidence(a: MemoryNode, b: MemoryNode, zone: ZoneId): List<Evidence> {
        val out = mutableListOf<Evidence>()
        val ra = a.recordedMs; val rb = b.recordedMs
        if (ra != null && rb != null) {
            val apart = abs(ra - rb)
            if (apart <= EVENT_GAP_MS) out += Evidence(LinkReason.RECORDED_TOGETHER, (apart / 60_000).toString(), 1.0f)
            else if (day(ra, zone) == day(rb, zone)) out += Evidence(LinkReason.SAME_DAY, "", 0.5f)
        }
        if (!a.folder.isNullOrBlank() && a.folder == b.folder) out += Evidence(LinkReason.SAME_FOLDER, a.folder, 0.3f)
        (a.tags intersect b.tags).sorted().take(3).forEach { out += Evidence(LinkReason.SHARED_TAG, it, 0.8f) }
        val sharedPlaylists = (a.playlists intersect b.playlists).size
        if (sharedPlaylists > 0) out += Evidence(LinkReason.SAME_PLAYLIST, sharedPlaylists.toString(), min(1f, 0.6f * sharedPlaylists))
        val da = a.descriptor; val db = b.descriptor
        if (da != null && db != null && da.size == db.size) {
            val s = GenomeBuilder.similarity(da, db)
            if (s >= SIMILAR_THRESHOLD) out += Evidence(LinkReason.SIMILAR_LOOK, (s * 100).toInt().toString(), ((s - 0.9f) * 5f).coerceIn(0.05f, 0.5f))
        }
        return out
    }

    /**
     * Groups videos with a known recording time into events: sorted by time, a new event starts
     * wherever more than [gapMs] passes between two videos. Only groups of [minSize] or more are kept.
     */
    fun events(nodes: List<MemoryNode>, gapMs: Long = EVENT_GAP_MS, minSize: Int = 2): List<MemoryEvent> {
        val timed = nodes.filter { it.recordedMs != null }.sortedWith(compareBy<MemoryNode> { it.recordedMs }.thenBy { it.id })
        val out = mutableListOf<MemoryEvent>()
        var group = mutableListOf<MemoryNode>()
        fun flush() {
            if (group.size >= minSize) out += MemoryEvent(group.map { it.id }, group.first().recordedMs!!, group.last().recordedMs!!)
            group = mutableListOf()
        }
        for (n in timed) {
            val last = group.lastOrNull()
            if (last != null && n.recordedMs!! - last.recordedMs!! > gapMs) flush()
            group += n
        }
        flush()
        return out
    }

    private fun day(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
}
