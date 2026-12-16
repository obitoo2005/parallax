package com.parallax.player.ui.parallel

import android.content.Context
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.parallax.core.timeline.ParallelSync
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ParallelLayout { SIDE_BY_SIDE, STACKED, OVERLAY }
enum class ParallelAudio { FIRST, SECOND, NONE }
enum class Side { FIRST, SECOND }

data class ParallelState(
    val first: LibraryVideo? = null,
    val second: LibraryVideo? = null,
    val playing: Boolean = false,
    val firstMs: Long = 0,
    val secondMs: Long = 0,
    val firstDurationMs: Long = 0,
    val secondDurationMs: Long = 0,
    val offsetMs: Long = 0,
    val linked: Boolean = true,
    /** Which video the seek bar and frame buttons move when the two aren't linked. */
    val selected: Side = Side.FIRST,
    val audio: ParallelAudio = ParallelAudio.FIRST,
    val layout: ParallelLayout = ParallelLayout.SIDE_BY_SIDE,
    /** Share of the space the first video gets, 0.2 to 0.8. */
    val split: Float = 0.5f,
    /** Opacity of the second video in overlay. */
    val overlayAlpha: Float = 0.5f,
    /** Set when this phone couldn't decode both videos at once; frames are compared one by one instead. */
    val frameFallback: Boolean = false,
    /** Width over height of each picture once the player knows it. */
    val firstAspect: Float? = null,
    val secondAspect: Float? = null,
    val error: String? = null,
)

/**
 * Parallel Reality: two local videos in one workspace, each in its own ExoPlayer. The second video
 * follows the first at an offset that the user sets, and is moved back into line when it drifts.
 */
@OptIn(UnstableApi::class)
@HiltViewModel
class ParallelViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val library: LibraryRepository,
    controller: PlayerController,
) : ViewModel() {
    val firstPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    val secondPlayer: ExoPlayer = ExoPlayer.Builder(context).build()

    private val _state = MutableStateFlow(ParallelState())
    val state: StateFlow<ParallelState> = _state.asStateFlow()

    /** Null while the library is loading. */
    val videos: StateFlow<List<LibraryVideo>?> = library.videos.map<List<LibraryVideo>, List<LibraryVideo>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        controller.pause()
        firstPlayer.addListener(listener(Side.FIRST))
        secondPlayer.addListener(listener(Side.SECOND))
        applyAudio()
        viewModelScope.launch {
            while (isActive) {
                tick()
                delay(if (_state.value.playing) 200 else 500)
            }
        }
    }

    private fun listener(side: Side) = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { publish() }
        override fun onPlaybackStateChanged(playbackState: Int) { publish() }
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
            _state.update { if (side == Side.FIRST) it.copy(firstAspect = ratio) else it.copy(secondAspect = ratio) }
        }
        override fun onPlayerError(error: PlaybackException) {
            val decoder = error.errorCode in DECODER_ERRORS
            _state.update {
                it.copy(
                    playing = false,
                    frameFallback = it.frameFallback || (decoder && it.first != null && it.second != null),
                    error = if (decoder) null else error.message ?: error.errorCodeName,
                )
            }
            firstPlayer.pause(); secondPlayer.pause()
            if (decoder) { firstPlayer.stop(); secondPlayer.stop() }
        }
    }

    fun open(firstId: Long?) {
        if (firstId == null || _state.value.first != null) return
        viewModelScope.launch { library.get(firstId)?.let { pick(Side.FIRST, it) } }
    }

    fun pick(side: Side, video: LibraryVideo) {
        val player = if (side == Side.FIRST) firstPlayer else secondPlayer
        _state.update {
            if (side == Side.FIRST) it.copy(first = video, firstAspect = null, frameFallback = false, error = null)
            else it.copy(second = video, secondAspect = null, frameFallback = false, error = null)
        }
        player.setMediaItem(MediaItem.fromUri(video.uri))
        player.setSeekParameters(SeekParameters.EXACT)
        player.prepare()
        val s = _state.value
        if (side == Side.SECOND) ParallelSync.target(firstPlayer.currentPosition, s.offsetMs, null)?.let { secondPlayer.seekTo(it) }
        publish()
    }

    fun togglePlay() {
        val s = _state.value
        if (s.frameFallback) return
        if (firstPlayer.isPlaying || secondPlayer.isPlaying) {
            firstPlayer.pause(); secondPlayer.pause()
        } else {
            if (s.linked) resync(force = true)
            if (s.first != null) firstPlayer.play()
            if (s.second != null) secondPlayer.play()
        }
        publish()
    }

    /** Seeks to [ms]: both videos when linked, otherwise only the selected one. */
    fun seek(ms: Long) {
        val s = _state.value
        if (s.frameFallback) {
            val t = ms.coerceAtLeast(0)
            _state.update {
                when {
                    it.linked -> it.copy(firstMs = t, secondMs = (t + it.offsetMs).coerceAtLeast(0))
                    it.selected == Side.SECOND -> it.copy(secondMs = t)
                    else -> it.copy(firstMs = t)
                }
            }
            return
        }
        if (!s.linked && s.selected == Side.SECOND) {
            secondPlayer.seekTo(ms.coerceAtLeast(0))
        } else {
            firstPlayer.seekTo(ms.coerceAtLeast(0))
            if (s.linked) ParallelSync.target(ms, s.offsetMs, s.secondDurationMs.takeIf { it > 0 })?.let { secondPlayer.seekTo(it) }
        }
        publish()
    }

    /** Moves by one frame (or [frames]) with both paused. */
    fun stepFrames(frames: Int) {
        firstPlayer.pause(); secondPlayer.pause()
        val s = _state.value
        val fps = (if (!s.linked && s.selected == Side.SECOND) secondPlayer else firstPlayer).videoFormat?.frameRate
        val delta = ParallelSync.frameMs(fps) * frames
        if (s.frameFallback) {
            seek((if (!s.linked && s.selected == Side.SECOND) s.secondMs else s.firstMs) + delta)
            return
        }
        val base = if (!s.linked && s.selected == Side.SECOND) secondPlayer.currentPosition else firstPlayer.currentPosition
        seek(base + delta)
    }

    fun nudgeOffset(deltaMs: Long) {
        _state.update { it.copy(offsetMs = it.offsetMs + deltaMs) }
        if (_state.value.frameFallback) {
            _state.update { it.copy(secondMs = (it.firstMs + it.offsetMs).coerceAtLeast(0)) }
        } else resync(force = true)
        publish()
    }

    fun resetOffset() = nudgeOffset(-_state.value.offsetMs)

    fun setLinked(linked: Boolean) {
        if (linked) {
            val s = _state.value
            val offset = if (s.frameFallback) ParallelSync.offsetFrom(s.firstMs, s.secondMs)
            else ParallelSync.offsetFrom(firstPlayer.currentPosition, secondPlayer.currentPosition)
            _state.update { it.copy(linked = true, offsetMs = offset, selected = Side.FIRST) }
        } else _state.update { it.copy(linked = false) }
        publish()
    }

    fun select(side: Side) = _state.update { it.copy(selected = side) }
    fun setLayout(layout: ParallelLayout) = _state.update { it.copy(layout = layout) }
    fun moveSplit(delta: Float) = _state.update { it.copy(split = (it.split + delta).coerceIn(0.2f, 0.8f)) }
    fun setOverlayAlpha(a: Float) = _state.update { it.copy(overlayAlpha = a.coerceIn(0f, 1f)) }

    fun setAudio(audio: ParallelAudio) {
        _state.update { it.copy(audio = audio) }
        applyAudio()
    }

    fun swap() {
        val s = _state.value
        val a = s.first ?: return
        val b = s.second ?: return
        val aPos = firstPlayer.currentPosition
        val bPos = secondPlayer.currentPosition
        pick(Side.FIRST, b); pick(Side.SECOND, a)
        firstPlayer.seekTo(bPos); secondPlayer.seekTo(aPos)
        _state.update {
            it.copy(
                offsetMs = -it.offsetMs,
                audio = when (it.audio) { ParallelAudio.FIRST -> ParallelAudio.SECOND; ParallelAudio.SECOND -> ParallelAudio.FIRST; else -> it.audio },
            )
        }
        applyAudio()
        publish()
    }

    /** Leaves the frame-by-frame view and tries live playback of both videos again. */
    fun retryLive() {
        val s = _state.value
        val a = s.first ?: return
        val b = s.second ?: return
        val aMs = s.firstMs; val bMs = s.secondMs
        pick(Side.FIRST, a); pick(Side.SECOND, b)
        firstPlayer.seekTo(aMs); secondPlayer.seekTo(bMs)
        publish()
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun applyAudio() {
        val a = _state.value.audio
        firstPlayer.volume = if (a == ParallelAudio.FIRST) 1f else 0f
        secondPlayer.volume = if (a == ParallelAudio.SECOND) 1f else 0f
    }

    private fun resync(force: Boolean) {
        val s = _state.value
        if (!s.linked || s.second == null) return
        val dur = secondPlayer.duration.takeIf { it != C.TIME_UNSET }
        val target = ParallelSync.target(firstPlayer.currentPosition, s.offsetMs, dur) ?: return
        if (force || ParallelSync.needsResync(firstPlayer.currentPosition, secondPlayer.currentPosition, s.offsetMs, dur)) secondPlayer.seekTo(target)
    }

    private fun tick() {
        if (_state.value.frameFallback) return
        if (firstPlayer.isPlaying) resync(force = false)
        publish()
    }

    private fun publish() {
        if (_state.value.frameFallback) return
        _state.update {
            it.copy(
                playing = firstPlayer.isPlaying || secondPlayer.isPlaying,
                firstMs = firstPlayer.currentPosition,
                secondMs = secondPlayer.currentPosition,
                firstDurationMs = firstPlayer.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0,
                secondDurationMs = secondPlayer.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0,
            )
        }
    }

    override fun onCleared() {
        firstPlayer.release()
        secondPlayer.release()
    }

    private companion object {
        val DECODER_ERRORS = setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )
    }
}
