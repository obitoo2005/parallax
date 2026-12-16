package com.parallax.player.ui.lens

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.parallax.core.vision.FocusPath
import com.parallax.core.vision.FocusPoint
import com.parallax.core.vision.GrayFrame
import com.parallax.core.vision.RegionTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class LensPhase { LOADING, SELECT, TRACKING, CHECK, DONE, FAILED }

/** A box as fractions of the frame. */
data class LensBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top

    companion object {
        val DEFAULT = LensBox(0.35f, 0.3f, 0.65f, 0.7f)
        fun of(p: FocusPoint) = LensBox(p.centerX - p.width / 2, p.centerY - p.height / 2, p.centerX + p.width / 2, p.centerY + p.height / 2)
    }
}

data class LensState(
    val phase: LensPhase = LensPhase.LOADING,
    val frame: Bitmap? = null,
    val frameMs: Long = 0,
    val aspect: Float = 16f / 9f,
    val box: LensBox = LensBox.DEFAULT,
    val points: List<FocusPoint> = emptyList(),
    val confidence: Float? = null,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val durationMs: Long = 0,
    val spanMs: Long = 15_000,
    val stepMs: Long = 250,
    /** True when the last check came from the user picking a point to fix rather than the tracker stopping. */
    val reviewing: Boolean = false,
    val error: String? = null,
)

/**
 * Focus Lens: the user boxes a subject on one frame and the box is followed forward frame by frame
 * with [RegionTracker]. Frames come from Android's frame extractor at a fixed step and are tracked
 * at about 320 pixels wide. When the match gets weak, tracking stops and asks the user to check the
 * box. The finished path drives a zoomed preview of the original video; nothing is written to the file.
 */
@HiltViewModel
class FocusLensViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(LensState())
    val state: StateFlow<LensState> = _state.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(context).build()

    private var uri: Uri? = null
    private var retriever: MediaMetadataRetriever? = null
    private val lock = Any()
    private var job: Job? = null
    private var gray: GrayFrame? = null
    private var tracker: RegionTracker? = null

    fun open(uri: Uri, positionMs: Long) {
        if (this.uri == uri) return
        this.uri = uri
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        _state.update { it.copy(startMs = positionMs) }
        showFrame(positionMs, LensPhase.SELECT)
    }

    fun retry() {
        val s = _state.value
        showFrame(s.frameMs.takeIf { s.frame != null } ?: s.startMs, if (s.points.isEmpty()) LensPhase.SELECT else LensPhase.DONE)
    }

    fun setBox(box: LensBox) {
        if (_state.value.phase == LensPhase.SELECT || _state.value.phase == LensPhase.CHECK) _state.update { it.copy(box = clamp(box)) }
    }

    fun setSpan(ms: Long) { if (_state.value.phase == LensPhase.SELECT) _state.update { it.copy(spanMs = ms) } }
    fun setStep(ms: Long) { if (_state.value.phase == LensPhase.SELECT) _state.update { it.copy(stepMs = ms) } }

    /** Starts following the boxed region from the frame on screen. */
    fun start() {
        val s = _state.value
        val g = gray ?: return
        if (s.phase != LensPhase.SELECT) return
        val (x, y, w, h) = pixels(s.box, g)
        tracker = RegionTracker(g, x, y, w, h)
        val end = if (s.durationMs > 0) min(s.frameMs + s.spanMs, s.durationMs - 1) else s.frameMs + s.spanMs
        val first = FocusPath.point(s.frameMs, x, y, w, h, g.width, g.height, 1f, manual = true)
        _state.update { it.copy(points = listOf(first), endMs = end, startMs = s.frameMs, confidence = 1f) }
        run(s.frameMs)
    }

    /** Stops tracking and keeps what was followed so far. */
    fun stop() {
        job?.cancel()
        _state.update { it.copy(phase = if (it.points.size > 1) LensPhase.DONE else LensPhase.SELECT) }
    }

    /** At a check: the box (as the user left it) is right, carry on from here. */
    fun confirmAndContinue() {
        val s = _state.value
        val g = gray ?: return
        if (s.phase != LensPhase.CHECK) return
        val (x, y, w, h) = pixels(s.box, g)
        val t = tracker
        tracker = if (t != null && t.boxWidth == w && t.boxHeight == h) t.also { it.correct(g, x, y) } else RegionTracker(g, x, y, w, h)
        val fixed = FocusPath.point(s.frameMs, x, y, w, h, g.width, g.height, 1f, manual = true)
        _state.update { st -> st.copy(points = st.points.filter { it.timeMs < s.frameMs } + fixed, confidence = 1f, reviewing = false) }
        run(s.frameMs)
    }

    /** At a check: end the path here. */
    fun finishHere() {
        job?.cancel()
        _state.update { it.copy(phase = if (it.points.size > 1) LensPhase.DONE else LensPhase.SELECT, reviewing = false) }
    }

    /** Opens a point of a finished path for correction; tracking then starts again from it. */
    fun review(point: FocusPoint) {
        val s = _state.value
        if (s.phase != LensPhase.DONE) return
        player.pause()
        _state.update { it.copy(box = LensBox.of(point), reviewing = true) }
        showFrame(point.timeMs, LensPhase.CHECK)
    }

    /** Throws the path away and goes back to boxing a region. */
    fun restart() {
        job?.cancel()
        player.pause()
        val start = _state.value.startMs
        _state.update { it.copy(points = emptyList(), confidence = null, reviewing = false) }
        showFrame(start, LensPhase.SELECT)
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun run(fromMs: Long) {
        job?.cancel()
        _state.update { it.copy(phase = LensPhase.TRACKING) }
        job = viewModelScope.launch {
            try {
                var t = fromMs
                while (true) {
                    val s = _state.value
                    t += s.stepMs
                    if (t > s.endMs) { _state.update { it.copy(phase = LensPhase.DONE) }; break }
                    val (bmp, g) = withContext(Dispatchers.IO) { decode(t) }
                    val tr = tracker ?: break
                    val m = withContext(Dispatchers.Default) { tr.step(g) }
                    gray = g
                    val pt = FocusPath.point(t, m.x, m.y, tr.boxWidth, tr.boxHeight, g.width, g.height, m.score)
                    val low = m.score < FocusPath.LOW_CONFIDENCE
                    _state.update {
                        it.copy(
                            frame = bmp, frameMs = t, box = LensBox.of(pt), points = it.points + pt, confidence = m.score,
                            phase = if (low) LensPhase.CHECK else LensPhase.TRACKING,
                        )
                    }
                    if (low) break
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // A frame that can't be read ends the path where it is.
                _state.update { it.copy(phase = if (it.points.size > 1) LensPhase.DONE else LensPhase.SELECT, error = e.message ?: "") }
            }
        }
    }

    private fun showFrame(ms: Long, phase: LensPhase) {
        if (uri == null) return
        job?.cancel()
        _state.update { it.copy(phase = LensPhase.LOADING) }
        job = viewModelScope.launch {
            try {
                val (bmp, g) = withContext(Dispatchers.IO) { decode(ms) }
                gray = g
                if (phase == LensPhase.CHECK) {
                    val b = _state.value.box
                    val (x, y, w, h) = pixels(b, g)
                    tracker = RegionTracker(g, x, y, w, h)
                }
                _state.update { it.copy(phase = phase, frame = bmp, frameMs = ms, aspect = bmp.width.toFloat() / bmp.height) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(phase = LensPhase.FAILED, error = e.message) }
            }
        }
    }

    private fun decode(ms: Long): Pair<Bitmap, GrayFrame> = synchronized(lock) {
        val source = uri ?: error("No video")
        val r = retriever ?: MediaMetadataRetriever().also {
            it.setDataSource(context, source)
            retriever = it
            val d = it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            _state.update { s -> s.copy(durationMs = d) }
        }
        val raw = r.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST) ?: error("No frame at this time")
        val display = scaled(raw, DISPLAY_WIDTH)
        val small = scaled(raw, TRACK_WIDTH)
        if (raw !== display && raw !== small) raw.recycle()
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val g = GrayFrame.fromArgb(px, small.width, small.height)
        if (small !== display) small.recycle()
        display to g
    }

    private fun scaled(b: Bitmap, maxWidth: Int): Bitmap {
        val src = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
        if (src.width <= maxWidth) return src
        val h = max(1, (src.height * maxWidth.toFloat() / src.width).roundToInt())
        return Bitmap.createScaledBitmap(src, maxWidth, h, true)
    }

    private data class Px(val x: Int, val y: Int, val w: Int, val h: Int)

    private fun pixels(b: LensBox, g: GrayFrame): Px {
        val w = (b.width * g.width).roundToInt().coerceIn(MIN_BOX, g.width)
        val h = (b.height * g.height).roundToInt().coerceIn(MIN_BOX, g.height)
        val x = (b.left * g.width).roundToInt().coerceIn(0, g.width - w)
        val y = (b.top * g.height).roundToInt().coerceIn(0, g.height - h)
        return Px(x, y, w, h)
    }

    private fun clamp(b: LensBox): LensBox {
        val w = b.width.coerceIn(MIN_FRACTION, 1f)
        val h = b.height.coerceIn(MIN_FRACTION, 1f)
        val l = b.left.coerceIn(0f, 1f - w)
        val t = b.top.coerceIn(0f, 1f - h)
        return LensBox(l, t, l + w, t + h)
    }

    override fun onCleared() {
        job?.cancel()
        player.release()
        val r = retriever ?: return
        Thread { synchronized(lock) { runCatching { r.release() } } }.start()
    }

    companion object {
        const val DISPLAY_WIDTH = 960
        const val TRACK_WIDTH = 320
        const val MIN_BOX = 8
        const val MIN_FRACTION = 0.04f
        val SPANS = listOf(5_000L, 15_000L, 60_000L, Long.MAX_VALUE / 4)
        val STEPS = listOf(100L, 250L, 500L)
    }
}
