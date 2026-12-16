package com.parallax.core.query

import com.parallax.core.model.Orientation
import com.parallax.core.model.VideoFacts
import com.parallax.core.model.WatchState

enum class SortField(val label: String) {
    DATE_ADDED("Date added"),
    DATE_TAKEN("Capture date"),
    DATE_MODIFIED("Date modified"),
    TITLE("Name"),
    DURATION("Duration"),
    SIZE("File size"),
    RESOLUTION("Resolution"),
    FRAME_RATE("Frame rate"),
    BITRATE("Bitrate"),
    LAST_WATCHED("Last watched"),
    WATCH_COUNT("Watch count"),
    FOLDER("Folder"),
}

data class SortOrder(val field: SortField = SortField.DATE_ADDED, val descending: Boolean = true)

/** Inclusive range filter. A null bound means "no limit on that side". */
data class LongRange(val min: Long? = null, val max: Long? = null) {
    fun matches(value: Long?): Boolean {
        if (min == null && max == null) return true
        if (value == null) return false
        if (min != null && value < min) return false
        if (max != null && value > max) return false
        return true
    }
}

data class LibraryFilter(
    val text: String = "",
    val watchStates: Set<WatchState> = emptySet(),
    val favoritesOnly: Boolean = false,
    val orientations: Set<Orientation> = emptySet(),
    val durationMs: LongRange = LongRange(),
    val sizeBytes: LongRange = LongRange(),
    val capturedMs: LongRange = LongRange(),
    val minHeightPixels: Int? = null,
    val minFrameRate: Float? = null,
    val videoCodecs: Set<String> = emptySet(),
    val hdr: Boolean? = null,
    val hasAudio: Boolean? = null,
    val hasSubtitles: Boolean? = null,
    val folders: Set<String> = emptySet(),
    val recentlyWatchedWithinMs: Long? = null,
    val recentlyAddedWithinMs: Long? = null,
    val problemFilesOnly: Boolean = false,
) {
    val isEmpty: Boolean get() = this == LibraryFilter()

    val activeCount: Int
        get() = listOf(
            text.isNotBlank(), watchStates.isNotEmpty(), favoritesOnly, orientations.isNotEmpty(),
            durationMs != LongRange(), sizeBytes != LongRange(), capturedMs != LongRange(),
            minHeightPixels != null, minFrameRate != null, videoCodecs.isNotEmpty(), hdr != null,
            hasAudio != null, hasSubtitles != null, folders.isNotEmpty(),
            recentlyWatchedWithinMs != null, recentlyAddedWithinMs != null, problemFilesOnly,
        ).count { it }
}

data class LibraryQuery(
    val filter: LibraryFilter = LibraryFilter(),
    val sort: SortOrder = SortOrder(),
)

object LibraryQueryEngine {

    fun apply(videos: List<VideoFacts>, query: LibraryQuery, nowMs: Long): List<VideoFacts> =
        sort(videos.filter { matches(it, query.filter, nowMs) }, query.sort)

    fun matches(v: VideoFacts, f: LibraryFilter, nowMs: Long): Boolean {
        if (f.text.isNotBlank()) {
            val needle = f.text.trim().lowercase()
            val haystack = buildString {
                append(v.title.lowercase()); append(' ')
                append(v.folder.orEmpty().lowercase()); append(' ')
                append(v.videoCodec.orEmpty().lowercase())
            }
            if (needle.split(' ').filter { it.isNotBlank() }.any { it !in haystack }) return false
        }
        if (f.watchStates.isNotEmpty() && v.watchState !in f.watchStates) return false
        if (f.favoritesOnly && !v.favorite) return false
        if (f.orientations.isNotEmpty() && v.orientation !in f.orientations) return false
        if (!f.durationMs.matches(v.durationMs)) return false
        if (!f.sizeBytes.matches(v.sizeBytes)) return false
        if (!f.capturedMs.matches(v.captureOrAddedMs)) return false
        f.minHeightPixels?.let { min ->
            val shortSide = listOfNotNull(v.width, v.height).minOrNull() ?: return false
            if (shortSide < min) return false
        }
        f.minFrameRate?.let { min -> if ((v.frameRate ?: return false) < min - 0.5f) return false }
        if (f.videoCodecs.isNotEmpty()) {
            val codec = v.videoCodec?.lowercase() ?: return false
            if (f.videoCodecs.none { codec.contains(it.lowercase()) }) return false
        }
        f.hdr?.let { if (v.isHdr != it) return false }
        f.hasAudio?.let { if (v.hasAudio != it) return false }
        f.hasSubtitles?.let { wanted -> if (((v.subtitleTrackCount ?: 0) > 0) != wanted) return false }
        if (f.folders.isNotEmpty() && v.folder !in f.folders) return false
        f.recentlyWatchedWithinMs?.let { w ->
            val last = v.lastWatchedMs ?: return false
            if (nowMs - last > w) return false
        }
        f.recentlyAddedWithinMs?.let { w -> if (nowMs - v.dateAddedMs > w) return false }
        if (f.problemFilesOnly && !v.probeFailed) return false
        return true
    }

    fun sort(videos: List<VideoFacts>, order: SortOrder): List<VideoFacts> {
        // Unknown values always sink to the end, whatever the direction.
        fun <T : Comparable<T>> by(selector: (VideoFacts) -> T?): Comparator<VideoFacts> =
            Comparator { a, b ->
                val x = selector(a)
                val y = selector(b)
                when {
                    x == null && y == null -> 0
                    x == null -> 1
                    y == null -> -1
                    order.descending -> y.compareTo(x)
                    else -> x.compareTo(y)
                }
            }

        val comparator: Comparator<VideoFacts> = when (order.field) {
            SortField.DATE_ADDED -> by { it.dateAddedMs }
            SortField.DATE_TAKEN -> by { it.dateTakenMs }
            SortField.DATE_MODIFIED -> by { it.dateModifiedMs }
            SortField.TITLE -> by { it.title.lowercase() }
            SortField.DURATION -> by { it.durationMs }
            SortField.SIZE -> by { it.sizeBytes }
            SortField.RESOLUTION -> by { v -> if (v.width != null && v.height != null) v.width.toLong() * v.height else null }
            SortField.FRAME_RATE -> by { it.frameRate }
            SortField.BITRATE -> by { it.bitrate }
            SortField.LAST_WATCHED -> by { it.lastWatchedMs }
            SortField.WATCH_COUNT -> by { it.watchCount }
            SortField.FOLDER -> by { it.folder?.lowercase() }
        }
        return videos.sortedWith(comparator.then(compareBy { it.id }))
    }
}
