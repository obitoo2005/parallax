package com.parallax.player.data.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Technical facts read from the file itself. Every field is null when the file does not say. */
data class ProbeResult(
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val rotation: Int?,
    val frameRate: Float?,
    val bitrate: Int?,
    val videoMime: String?,
    val audioMime: String?,
    val audioChannels: Int?,
    val audioSampleRate: Int?,
    val audioTrackCount: Int,
    val subtitleTrackCount: Int,
    val hasAudio: Boolean?,
    val colorTransfer: Int?,
    val colorStandard: Int?,
    val isHdr: Boolean?,
    val latitude: Double?,
    val longitude: Double?,
)

@Singleton
class MetadataProbe @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Throws if the file can't be opened at all; the caller records it as a problem file. */
    fun probe(uri: Uri): ProbeResult {
        var duration: Long? = null
        var width: Int? = null
        var height: Int? = null
        var rotation: Int? = null
        var bitrate: Int? = null
        var hasAudio: Boolean? = null
        var frameCount: Int? = null
        var captureFps: Float? = null
        var location: Pair<Double, Double>? = null
        var retrieverTransfer: Int? = null
        var retrieverStandard: Int? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            fun meta(key: Int) = retriever.extractMetadata(key)
            duration = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            width = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.takeIf { it > 0 }
            height = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.takeIf { it > 0 }
            rotation = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            bitrate = meta(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.takeIf { it > 0 }
            hasAudio = meta(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)?.let { it == "yes" }
            captureFps = meta(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.takeIf { it > 0 }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                frameCount = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull()?.takeIf { it > 0 }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                retrieverTransfer = meta(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull()
                retrieverStandard = meta(MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)?.toIntOrNull()
            }
            location = parseIso6709(meta(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        } finally {
            retriever.release()
        }

        var videoMime: String? = null
        var audioMime: String? = null
        var audioChannels: Int? = null
        var sampleRate: Int? = null
        var trackFps: Float? = null
        var audioTracks = 0
        var textTracks = 0
        var transfer: Int? = retrieverTransfer
        var standard: Int? = retrieverStandard
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoMime == null -> {
                        videoMime = mime
                        trackFps = f.numberOrNull(MediaFormat.KEY_FRAME_RATE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            transfer = transfer ?: f.intOrNull(MediaFormat.KEY_COLOR_TRANSFER)
                            standard = standard ?: f.intOrNull(MediaFormat.KEY_COLOR_STANDARD)
                        }
                    }
                    mime.startsWith("audio/") -> {
                        audioTracks++
                        if (audioMime == null) {
                            audioMime = mime
                            audioChannels = f.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
                            sampleRate = f.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                        }
                    }
                    mime.startsWith("text/") || mime.startsWith("application/x-subrip") ||
                        mime.contains("vtt") || mime.contains("ttml") || mime.contains("ass") -> textTracks++
                }
            }
        } catch (_: Exception) {
            // Some containers (e.g. AVI, FLV) aren't readable by MediaExtractor; ExoPlayer may still play them.
        } finally {
            extractor.release()
        }

        val fps = trackFps
            ?: if (frameCount != null && duration != null && duration > 0) frameCount * 1000f / duration else null
        // HDR transfer functions: ST2084 (PQ, value 6) and HLG (7).
        val hdr = transfer?.let { it == MediaFormat.COLOR_TRANSFER_ST2084 || it == MediaFormat.COLOR_TRANSFER_HLG }
            ?: if (videoMime == "video/dolby-vision") true else null

        return ProbeResult(
            durationMs = duration,
            width = width,
            height = height,
            rotation = rotation,
            frameRate = fps ?: captureFps,
            bitrate = bitrate,
            videoMime = videoMime,
            audioMime = audioMime,
            audioChannels = audioChannels,
            audioSampleRate = sampleRate,
            audioTrackCount = audioTracks,
            subtitleTrackCount = textTracks,
            hasAudio = hasAudio ?: if (audioTracks > 0) true else null,
            colorTransfer = transfer,
            colorStandard = standard,
            isHdr = hdr,
            latitude = location?.first,
            longitude = location?.second,
        )
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.numberOrNull(key: String): Float? {
        if (!containsKey(key)) return null
        return runCatching { getInteger(key).toFloat() }.getOrNull()
            ?: runCatching { getFloat(key) }.getOrNull()
    }

    companion object {
        /** "+37.4219-122.0840/" -> (37.4219, -122.0840). */
        fun parseIso6709(s: String?): Pair<Double, Double>? {
            if (s.isNullOrBlank()) return null
            val m = Regex("([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)").find(s) ?: return null
            val lat = m.groupValues[1].toDoubleOrNull() ?: return null
            val lon = m.groupValues[2].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            if (lat == 0.0 && lon == 0.0) return null
            return lat to lon
        }
    }
}
