package com.parallax.core.format

import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {
    /** 75_000 -> "1:15", 3_725_000 -> "1:02:05". */
    fun duration(ms: Long?, unknown: String = "--:--"): String {
        if (ms == null || ms < 0) return unknown
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec / 60) % 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Timestamp with milliseconds for precision mode: "01:02:05.120". */
    fun precise(ms: Long): String {
        val sign = if (ms < 0) "-" else ""
        val a = abs(ms)
        return "%s%02d:%02d:%02d.%03d".format(sign, a / 3_600_000, (a / 60_000) % 60, (a / 1000) % 60, a % 1000)
    }

    fun bytes(b: Long?, unknown: String = "Unknown"): String {
        if (b == null || b < 0) return unknown
        if (b < 1024) return "$b B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = b / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
        return if (v >= 100) "${v.roundToInt()} ${units[i]}" else "%.1f %s".format(v, units[i])
    }

    fun bitrate(bps: Int?, unknown: String = "Unknown"): String {
        if (bps == null || bps <= 0) return unknown
        return if (bps >= 1_000_000) "%.1f Mbps".format(bps / 1_000_000.0) else "${bps / 1000} kbps"
    }

    fun resolutionLabel(width: Int?, height: Int?): String? {
        if (width == null || height == null || width <= 0 || height <= 0) return null
        val short = minOf(width, height)
        return when {
            short >= 4320 -> "8K"
            short >= 2160 -> "4K"
            short >= 1440 -> "1440p"
            short >= 1080 -> "1080p"
            short >= 720 -> "720p"
            short >= 480 -> "480p"
            else -> "${short}p"
        }
    }

    fun aspectRatio(width: Int?, height: Int?): String? {
        if (width == null || height == null || width <= 0 || height <= 0) return null
        val known = listOf(16 to 9, 9 to 16, 4 to 3, 3 to 4, 1 to 1, 21 to 9, 2 to 1, 3 to 2, 2 to 3, 5 to 4)
        val r = width.toDouble() / height
        known.firstOrNull { (a, b) -> abs(r - a.toDouble() / b) < 0.02 }?.let { return "${it.first}:${it.second}" }
        return "%.2f:1".format(r)
    }

    fun frameRate(fps: Float?, unknown: String = "Unknown"): String =
        if (fps == null || fps <= 0f) unknown else if (abs(fps - fps.roundToInt()) < 0.01f) "${fps.roundToInt()} fps" else "%.2f fps".format(fps)

    /** "video/hevc" -> "HEVC", "audio/mp4a-latm" -> "AAC". */
    fun codecName(mime: String?): String? {
        if (mime == null) return null
        return when (mime.lowercase()) {
            "video/avc" -> "H.264 (AVC)"
            "video/hevc" -> "H.265 (HEVC)"
            "video/av01" -> "AV1"
            "video/x-vnd.on2.vp8" -> "VP8"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/mpeg2" -> "MPEG-2"
            "video/mp4v-es" -> "MPEG-4 Part 2"
            "video/3gpp" -> "H.263"
            "video/dolby-vision" -> "Dolby Vision"
            "audio/mp4a-latm" -> "AAC"
            "audio/mpeg" -> "MP3"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/flac" -> "FLAC"
            "audio/ac3" -> "AC-3"
            "audio/eac3" -> "E-AC-3"
            "audio/eac3-joc" -> "E-AC-3 JOC (Atmos)"
            "audio/ac4" -> "AC-4"
            "audio/3gpp" -> "AMR-NB"
            "audio/amr-wb" -> "AMR-WB"
            "audio/raw" -> "PCM"
            else -> mime.substringAfter('/').uppercase()
        }
    }

    /** "video/x-matroska" -> "MKV". */
    fun containerName(mime: String?, fileName: String?): String? {
        val byMime = when (mime?.lowercase()) {
            "video/mp4" -> "MP4"
            "video/x-matroska", "video/matroska" -> "MKV"
            "video/webm" -> "WebM"
            "video/quicktime" -> "MOV"
            "video/3gpp", "video/3gpp2" -> "3GP"
            "video/avi", "video/x-msvideo" -> "AVI"
            "video/mp2t" -> "MPEG-TS"
            "video/mpeg" -> "MPEG"
            "video/x-flv" -> "FLV"
            "video/x-ms-wmv" -> "WMV"
            "video/ogg" -> "OGV"
            else -> null
        }
        return byMime ?: fileName?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() && it.length <= 5 }?.uppercase()
    }

    fun channels(count: Int?): String? = when (count) {
        null -> null
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> "$count channels"
    }
}
