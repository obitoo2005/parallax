package com.parallax.player.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.parallax.core.analysis.Analysis
import com.parallax.core.analysis.FrameSample
import com.parallax.core.analysis.VideoAnalysis
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Measures a video on the device: decodes sampled frames with MediaMetadataRetriever and the audio
 * track with MediaCodec. Nothing is guessed; a step that cannot run leaves its part empty.
 *
 * Frames come from the nearest sync frame, so timestamps are approximate to the keyframe spacing.
 */
@Singleton
class VideoAnalyzer @Inject constructor(@ApplicationContext private val context: Context) {

    class Result(val analysis: VideoAnalysis, val intervalMs: Long)

    /** Sample spacing: about 600 samples per video, never closer than 1 s or further than 10 s. */
    fun intervalFor(durationMs: Long): Long = (durationMs / 600).coerceIn(1_000L, 10_000L)

    suspend fun analyze(uri: Uri, knownDurationMs: Long?, onProgress: (Float) -> Unit = {}): Result {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val duration = knownDurationMs?.takeIf { it > 0 }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: throw IllegalStateException("Unknown duration")
            val interval = intervalFor(duration)
            val count = (duration / interval).toInt().coerceAtLeast(1)
            val frames = ArrayList<FrameSample>(count)
            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                val t = i * interval
                frameAt(retriever, t)?.let { frames += it }
                onProgress(0.6f * (i + 1) / count)
            }
            val audioWindow = 250L
            val audio = runCatching { audioLoudness(uri, audioWindow, duration) { onProgress(0.6f + 0.4f * it) } }.getOrNull()
            onProgress(1f)
            return Result(VideoAnalysis(duration, frames, audioWindow, audio), interval)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun frameAt(retriever: MediaMetadataRetriever, timeMs: Long): FrameSample? {
        val us = timeMs * 1000
        val bitmap: Bitmap = (
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 64, 64)
            } else {
                retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            ) ?: return null
        return try {
            sample(timeMs, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun sample(timeMs: Long, source: Bitmap): FrameSample {
        val side = FrameSample.GRID_SIDE
        val small = source.scale(side, side, filter = true)
        val pixels = IntArray(side * side)
        small.getPixels(pixels, 0, side, 0, 0, side, side)
        if (small !== source) small.recycle()
        var r = 0L; var g = 0L; var b = 0L
        val grid = ByteArray(FrameSample.GRID_CELLS)
        for (i in pixels.indices) {
            val p = pixels[i]
            val pr = (p shr 16) and 0xFF; val pg = (p shr 8) and 0xFF; val pb = p and 0xFF
            r += pr; g += pg; b += pb
            grid[i] = ((0.2126f * pr + 0.7152f * pg + 0.0722f * pb).toInt().coerceIn(0, 255)).toByte()
        }
        val n = pixels.size * 255f
        return FrameSample(timeMs, r / n, g / n, b / n, grid)
    }

    /** Loudness in dBFS per [windowMs] window of the first audio track, or null without audio. */
    private suspend fun audioLoudness(uri: Uri, windowMs: Long, durationMs: Long, onProgress: (Float) -> Unit): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val windows = (durationMs / windowMs).toInt() + 1
            val sums = DoubleArray(windows)
            val counts = IntArray(windows)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastReport = 0L
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    outIndex >= 0 -> {
                        val out = codec.getOutputBuffer(outIndex)
                        if (out != null && info.size > 0) {
                            out.position(info.offset); out.limit(info.offset + info.size)
                            out.order(ByteOrder.nativeOrder())
                            val bytesPerSample = if (floatPcm) 4 else 2
                            val frames = info.size / (bytesPerSample * channels)
                            val startMs = info.presentationTimeUs / 1000
                            for (fIndex in 0 until frames) {
                                var acc = 0.0
                                for (c in 0 until channels) {
                                    val v = if (floatPcm) out.float * 32768.0 else out.short.toDouble()
                                    acc += v
                                }
                                val mono = acc / channels
                                val t = startMs + fIndex * 1000L / sampleRate
                                val w = (t / windowMs).toInt()
                                if (w in 0 until windows) { sums[w] += mono * mono; counts[w]++ }
                            }
                            if (startMs - lastReport > 5_000) { lastReport = startMs; onProgress((startMs.toFloat() / durationMs).coerceIn(0f, 1f)) }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            val filled = counts.indexOfLast { it > 0 }
            if (filled < 0) return null
            return FloatArray(filled + 1) { Analysis.rmsDb(sums[it], counts[it]) }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
