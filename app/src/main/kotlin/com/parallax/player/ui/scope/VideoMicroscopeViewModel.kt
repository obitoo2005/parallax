package com.parallax.player.ui.scope

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.timeline.ParallelSync
import com.parallax.core.visual.FrameScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** One decoded frame and what the scopes measured in it. */
class ScopeFrame(
    val bitmap: Bitmap,
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    /** The frame's size in the video, when it was scaled down to fit in memory. */
    val sourceWidth: Int,
    val sourceHeight: Int,
    val positionMs: Long,
    val histogram: FrameScope.Histogram,
    val waveform: Bitmap,
)

sealed interface ScopeState {
    data object Loading : ScopeState
    data class Ready(val frame: ScopeFrame, val refreshing: Boolean = false) : ScopeState
    data class Failed(val message: String?) : ScopeState
}

/**
 * Video Microscope: asks Android's frame extractor for the decoded frame closest to a time, then
 * measures it. Frames above about 8.3 million pixels (beyond 4K) are scaled down first.
 */
@HiltViewModel
class VideoMicroscopeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow<ScopeState>(ScopeState.Loading)
    val state: StateFlow<ScopeState> = _state.asStateFlow()

    private var uri: Uri? = null
    private var frameRate: Float? = null
    private var durationMs: Long = 0
    private var job: Job? = null
    private var retriever: MediaMetadataRetriever? = null
    private val lock = Any()
    private var lastRequestMs = 0L

    fun open(uri: Uri, positionMs: Long, frameRate: Float?) {
        if (this.uri == uri) return
        this.uri = uri
        this.frameRate = frameRate?.takeIf { it > 0f }
        load(positionMs)
    }

    val frameMs: Long get() = ParallelSync.frameMs(frameRate)

    fun step(frames: Int) {
        val current = (_state.value as? ScopeState.Ready)?.frame?.positionMs ?: return
        val target = (current + frames * frameMs).coerceAtLeast(0)
        load(if (durationMs > 0) target.coerceAtMost(durationMs - 1) else target)
    }

    fun retry() = load(lastRequestMs)

    private fun load(positionMs: Long) {
        val u = uri ?: return
        lastRequestMs = positionMs
        job?.cancel()
        val previous = _state.value as? ScopeState.Ready
        _state.value = previous?.copy(refreshing = true) ?: ScopeState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                withContext(Dispatchers.IO) { ScopeState.Ready(decode(u, positionMs)) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ScopeState.Failed(e.message)
            }
        }
    }

    // The frame extractor isn't safe to use from two threads, and a cancelled decode keeps running.
    private fun decode(uri: Uri, positionMs: Long): ScopeFrame = synchronized(lock) { decodeLocked(uri, positionMs) }

    private fun decodeLocked(uri: Uri, positionMs: Long): ScopeFrame {
        val r = retriever ?: MediaMetadataRetriever().also {
            it.setDataSource(context, uri)
            retriever = it
            durationMs = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            if (frameRate == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && durationMs > 0) {
                val count = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
                if (count != null && count > 0) frameRate = count * 1000f / durationMs
            }
        }
        val raw = r.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: error("No frame at this time")
        val sourceW = raw.width; val sourceH = raw.height
        var bmp = if (raw.config == Bitmap.Config.ARGB_8888) raw else raw.copy(Bitmap.Config.ARGB_8888, false).also { raw.recycle() }
        val pixelsCount = bmp.width.toLong() * bmp.height
        if (pixelsCount > MAX_PIXELS) {
            val scale = kotlin.math.sqrt(MAX_PIXELS.toDouble() / pixelsCount)
            val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), false)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        val w = bmp.width; val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val histogram = FrameScope.histogram(pixels)
        val wf = FrameScope.waveform(pixels, w, h, columns = minOf(w, 320), levels = 128)
        return ScopeFrame(bmp, pixels, w, h, sourceW, sourceH, positionMs, histogram, waveformBitmap(wf))
    }

    /** Draws the waveform as a picture: brighter where more pixels share a level, level 0 at the bottom. */
    private fun waveformBitmap(wf: FrameScope.Waveform): Bitmap {
        val out = IntArray(wf.columns * wf.levels)
        val logMax = kotlin.math.ln(1.0 + wf.max).coerceAtLeast(1e-6)
        for (c in 0 until wf.columns) for (l in 0 until wf.levels) {
            val n = wf.count(c, l)
            if (n == 0) continue
            val a = (kotlin.math.ln(1.0 + n) / logMax * 255).toInt().coerceIn(40, 255)
            out[(wf.levels - 1 - l) * wf.columns + c] = (a shl 24) or 0x7CFFB2
        }
        return Bitmap.createBitmap(out, wf.columns, wf.levels, Bitmap.Config.ARGB_8888)
    }

    override fun onCleared() {
        job?.cancel()
        val r = retriever ?: return
        Thread { synchronized(lock) { runCatching { r.release() } } }.start()
    }

    private companion object {
        const val MAX_PIXELS = 3840L * 2160L
    }
}
