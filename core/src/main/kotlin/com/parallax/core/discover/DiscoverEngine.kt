package com.parallax.core.discover

import com.parallax.core.model.VideoFacts
import com.parallax.core.model.WatchState
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

enum class SectionKind(val title: String, val subtitle: String) {
    CONTINUE("Continue watching", "Pick up where you stopped"),
    RECENTLY_ADDED("Recently added", "New on this device"),
    ON_THIS_DAY("On this day", "Recorded on this date in earlier years"),
    THIS_WEEK("This week", "Recorded in the last seven days"),
    RECENTLY_WATCHED("Recently watched", "Your last sessions"),
    NEVER_OPENED("Never opened", "Videos you haven't played yet"),
    QUICK_WATCHES("Quick watches", "Under three minutes"),
    LONG_FORM("Long form", "Twenty minutes or more"),
    FORGOTTEN("Forgotten", "Watched once, not opened in 90 days"),
    MOST_REPLAYED("Most replayed", "The ones you keep coming back to"),
    FAVORITES("Favorites", "Starred by you"),
    TIME_CAPSULE("Time capsule", "From over a year ago"),
}

data class DiscoverSection(val kind: SectionKind, val videos: List<VideoFacts>)

/**
 * Builds the Discover screen from real library data only. A section appears only when it has
 * content; nothing here fabricates engagement signals.
 */
object DiscoverEngine {
    private const val DAY = 24L * 60 * 60 * 1000
    private const val ROW = 20

    fun sections(videos: List<VideoFacts>, nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): List<DiscoverSection> {
        if (videos.isEmpty()) return emptyList()
        val out = mutableListOf<DiscoverSection>()
        fun add(kind: SectionKind, list: List<VideoFacts>) { if (list.isNotEmpty()) out += DiscoverSection(kind, list.take(ROW)) }

        add(SectionKind.CONTINUE, videos.filter { it.watchState == WatchState.IN_PROGRESS && it.positionMs > 0 }
            .sortedByDescending { it.lastWatchedMs ?: 0 })
        add(SectionKind.RECENTLY_ADDED, videos.filter { nowMs - it.dateAddedMs <= 14 * DAY }.sortedByDescending { it.dateAddedMs })
        add(SectionKind.ON_THIS_DAY, onThisDay(videos, nowMs, timeZone))
        add(SectionKind.THIS_WEEK, videos.filter { nowMs - it.captureOrAddedMs in 0..(7 * DAY) }.sortedByDescending { it.captureOrAddedMs })
        add(SectionKind.FAVORITES, videos.filter { it.favorite }.sortedByDescending { it.lastWatchedMs ?: it.dateAddedMs })
        add(SectionKind.RECENTLY_WATCHED, videos.filter { it.lastWatchedMs != null }.sortedByDescending { it.lastWatchedMs })
        add(SectionKind.NEVER_OPENED, videos.filter { it.watchCount == 0 && it.positionMs == 0L }.sortedByDescending { it.dateAddedMs })
        add(SectionKind.QUICK_WATCHES, videos.filter { (it.durationMs ?: Long.MAX_VALUE) < 3 * 60_000 && !it.completed }
            .sortedByDescending { it.dateAddedMs })
        add(SectionKind.LONG_FORM, videos.filter { (it.durationMs ?: 0) >= 20 * 60_000 }.sortedByDescending { it.dateAddedMs })
        add(SectionKind.MOST_REPLAYED, videos.filter { it.watchCount >= 3 }.sortedByDescending { it.watchCount })
        add(SectionKind.FORGOTTEN, videos.filter { v ->
            val last = v.lastWatchedMs
            last != null && nowMs - last > 90 * DAY
        }.sortedBy { it.lastWatchedMs })
        add(SectionKind.TIME_CAPSULE, timeCapsule(videos, nowMs))
        return out
    }

    fun onThisDay(videos: List<VideoFacts>, nowMs: Long, tz: TimeZone): List<VideoFacts> {
        val now = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        val cal = Calendar.getInstance(tz)
        return videos.filter { v ->
            val taken = v.dateTakenMs ?: return@filter false
            cal.timeInMillis = taken
            cal.get(Calendar.YEAR) < now.get(Calendar.YEAR) &&
                cal.get(Calendar.MONTH) == now.get(Calendar.MONTH) &&
                cal.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH)
        }.sortedByDescending { it.dateTakenMs }
    }

    /** Old videos, favouring ones watched rarely. Deterministic per day so the row doesn't reshuffle on every recomposition. */
    fun timeCapsule(videos: List<VideoFacts>, nowMs: Long): List<VideoFacts> {
        val old = videos.filter { nowMs - it.captureOrAddedMs > 365 * DAY }
        val rnd = Random(nowMs / DAY)
        return old.sortedBy { it.watchCount * 10 + rnd.nextInt(10) }
    }
}

data class SurpriseRules(
    val includeWatched: Boolean = true,
    val maxDurationMs: Long? = null,
    val minDurationMs: Long? = null,
    val avoidRecentlyWatchedWithinMs: Long? = 3 * 24L * 60 * 60 * 1000,
    val favoritesOnly: Boolean = false,
)

object SurpriseMe {
    fun pick(videos: List<VideoFacts>, rules: SurpriseRules, nowMs: Long, random: Random = Random.Default): VideoFacts? {
        val pool = videos.filter { v ->
            (rules.includeWatched || v.watchState != WatchState.WATCHED) &&
                (rules.maxDurationMs == null || (v.durationMs ?: Long.MAX_VALUE) <= rules.maxDurationMs) &&
                (rules.minDurationMs == null || (v.durationMs ?: 0) >= rules.minDurationMs) &&
                (!rules.favoritesOnly || v.favorite) &&
                (rules.avoidRecentlyWatchedWithinMs == null || v.lastWatchedMs == null ||
                    nowMs - v.lastWatchedMs > rules.avoidRecentlyWatchedWithinMs)
        }
        if (pool.isEmpty()) return null
        // Weight unwatched and rarely watched videos higher: rediscovery, not repetition.
        val weights = pool.map { 1.0 / (1 + it.watchCount) }
        var r = random.nextDouble() * weights.sum()
        for ((i, w) in weights.withIndex()) { r -= w; if (r <= 0) return pool[i] }
        return pool.last()
    }
}
