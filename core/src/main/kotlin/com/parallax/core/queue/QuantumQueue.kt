package com.parallax.core.queue

import com.parallax.core.model.Orientation
import com.parallax.core.model.VideoFacts
import com.parallax.core.model.WatchState
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

/** The conditions of a Quantum Queue. Every field is optional; an empty rule set queues the whole library. */
data class QueueRules(
    val maxCount: Int? = null,
    val shorterThanMs: Long? = null,
    val longerThanMs: Long? = null,
    val skipWatched: Boolean = false,
    val unfinishedFirst: Boolean = false,
    val orientation: Orientation? = null,
    /** Only these folders; empty means any folder. */
    val folders: List<String> = emptyList(),
    /** Take videos from [folders] in turn. Needs at least two folders. */
    val alternateFolders: Boolean = false,
    /** Only videos recorded on the same calendar day as [sameDayAsVideoId]. */
    val sameDayAsVideoId: Long? = null,
    val shuffle: Boolean = false,
    /** Leave out videos watched within this many days. */
    val skipWatchedWithinDays: Int? = null,
    /** Stop adding videos once the queue would run past this long. */
    val stopAfterMs: Long? = null,
    /** Manual overrides: always first, in this order. */
    val pinnedIds: List<Long> = emptyList(),
    /** Manual overrides: never queued. */
    val excludedIds: Set<Long> = emptySet(),
    /** Same seed, same order: makes the preview deterministic. */
    val seed: Long = 0,
)

/** Why a video was left out, so the preview can explain itself. */
enum class Exclusion { EXCLUDED, WATCHED, RECENTLY_WATCHED, TOO_LONG, TOO_SHORT, UNKNOWN_LENGTH, ORIENTATION, FOLDER, OTHER_DAY, OVER_TIME, OVER_COUNT }

data class QueuePlan(
    val videos: List<VideoFacts>,
    val totalMs: Long,
    /** Videos whose length is unknown; their time isn't in [totalMs]. */
    val unknownLengthCount: Int,
    val excluded: Map<Exclusion, Int>,
)

object QuantumQueue {

    fun build(library: List<VideoFacts>, rules: QueueRules, nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): QueuePlan {
        val excluded = linkedMapOf<Exclusion, Int>()
        fun out(e: Exclusion) { excluded[e] = (excluded[e] ?: 0) + 1 }

        val byId = library.associateBy { it.id }
        val dayKey = { ms: Long -> Calendar.getInstance(timeZone).apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) } }
        val targetDay = rules.sameDayAsVideoId?.let { byId[it] }?.let { dayKey(it.captureOrAddedMs) }
        val recentCutoff = rules.skipWatchedWithinDays?.let { nowMs - it * 86_400_000L }

        val pinned = rules.pinnedIds.mapNotNull { byId[it] }.filter { it.id !in rules.excludedIds }
        val candidates = library.filter { v ->
            when {
                v.id in rules.pinnedIds -> false
                v.id in rules.excludedIds -> { out(Exclusion.EXCLUDED); false }
                rules.skipWatched && v.watchState == WatchState.WATCHED -> { out(Exclusion.WATCHED); false }
                recentCutoff != null && (v.lastWatchedMs ?: 0) >= recentCutoff -> { out(Exclusion.RECENTLY_WATCHED); false }
                (rules.shorterThanMs != null || rules.longerThanMs != null) && v.durationMs == null -> { out(Exclusion.UNKNOWN_LENGTH); false }
                rules.shorterThanMs != null && v.durationMs!! >= rules.shorterThanMs -> { out(Exclusion.TOO_LONG); false }
                rules.longerThanMs != null && v.durationMs!! <= rules.longerThanMs -> { out(Exclusion.TOO_SHORT); false }
                rules.orientation != null && v.orientation != rules.orientation -> { out(Exclusion.ORIENTATION); false }
                rules.folders.isNotEmpty() && v.folder !in rules.folders -> { out(Exclusion.FOLDER); false }
                targetDay != null && dayKey(v.captureOrAddedMs) != targetDay -> { out(Exclusion.OTHER_DAY); false }
                else -> true
            }
        }

        val random = Random(rules.seed)
        fun order(list: List<VideoFacts>): List<VideoFacts> {
            val base = if (rules.shuffle) list.shuffled(random) else list.sortedBy { it.captureOrAddedMs }
            return if (rules.unfinishedFirst) base.sortedBy { if (it.watchState == WatchState.IN_PROGRESS) 0 else 1 } else base
        }

        val ordered = if (rules.alternateFolders && rules.folders.size >= 2) {
            val lanes = rules.folders.map { f -> ArrayDeque(order(candidates.filter { it.folder == f })) }
            buildList { while (lanes.any { it.isNotEmpty() }) for (lane in lanes) lane.removeFirstOrNull()?.let(::add) }
        } else {
            order(candidates)
        }

        val result = mutableListOf<VideoFacts>()
        var total = 0L
        var unknown = 0
        for (v in pinned + ordered) {
            if (rules.maxCount != null && result.size >= rules.maxCount) { out(Exclusion.OVER_COUNT); continue }
            val d = v.durationMs
            if (rules.stopAfterMs != null && d != null && result.isNotEmpty() && total + d > rules.stopAfterMs) { out(Exclusion.OVER_TIME); continue }
            result += v
            if (d == null) unknown++ else total += d
        }
        return QueuePlan(result, total, unknown, excluded)
    }
}
