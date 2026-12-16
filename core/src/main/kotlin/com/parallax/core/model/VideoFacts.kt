package com.parallax.core.model

/**
 * The platform-independent view of one indexed video plus the user's history with it.
 *
 * Nullable fields mean "unknown" (not probed, or not reported by the file). They are never
 * collapsed into zero, so the UI can tell "0 seconds" apart from "unavailable".
 */
data class VideoFacts(
    val id: Long,
    val title: String,
    val folder: String?,
    val mimeType: String?,
    val durationMs: Long?,
    val sizeBytes: Long?,
    val width: Int?,
    val height: Int?,
    val rotationDegrees: Int?,
    val frameRate: Float?,
    val videoCodec: String?,
    val audioCodec: String?,
    val hasAudio: Boolean?,
    val isHdr: Boolean?,
    val subtitleTrackCount: Int?,
    val dateAddedMs: Long,
    val dateModifiedMs: Long?,
    val dateTakenMs: Long?,
    val bitrate: Int?,
    val probeFailed: Boolean = false,
    // User state
    val positionMs: Long = 0,
    val watchCount: Int = 0,
    val lastWatchedMs: Long? = null,
    val completed: Boolean = false,
    val favorite: Boolean = false,
    val watchedFraction: Float = 0f,
) {
    /** Width and height as displayed, after applying the rotation stored in the file. */
    val displayWidth: Int?
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width
    val displayHeight: Int?
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val orientation: Orientation?
        get() {
            val w = displayWidth ?: return null
            val h = displayHeight ?: return null
            if (w <= 0 || h <= 0) return null
            val ratio = w.toFloat() / h
            return when {
                ratio > 1.05f -> Orientation.LANDSCAPE
                ratio < 0.95f -> Orientation.PORTRAIT
                else -> Orientation.SQUARE
            }
        }

    /** The best date we know for when the video was recorded. */
    val captureOrAddedMs: Long get() = dateTakenMs ?: dateAddedMs

    val watchState: WatchState
        get() = when {
            completed -> WatchState.WATCHED
            watchCount == 0 && positionMs <= 0 -> WatchState.UNWATCHED
            else -> WatchState.IN_PROGRESS
        }

    val progressFraction: Float
        get() {
            val d = durationMs ?: return 0f
            if (d <= 0 || completed) return 0f
            return (positionMs.toFloat() / d).coerceIn(0f, 1f)
        }
}

enum class Orientation { LANDSCAPE, PORTRAIT, SQUARE }

enum class WatchState { UNWATCHED, IN_PROGRESS, WATCHED }
