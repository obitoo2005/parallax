package com.parallax.player.playback

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.room.withTransaction
import com.parallax.core.analysis.Analysis
import com.parallax.core.analysis.AnalysisCodec
import com.parallax.core.analysis.TimeSpan
import com.parallax.core.queue.PlaybackDna
import com.parallax.core.queue.ResolvedDna
import com.parallax.player.data.db.toRule
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.core.timeline.ReplayHeat
import com.parallax.core.timeline.TimeRange
import com.parallax.core.timeline.WatchRanges
import com.parallax.player.data.db.CheckpointEntity
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.PlaybackSessionEntity
import com.parallax.player.data.db.VideoStateEntity
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.SettingsRepository
import com.parallax.player.data.settings.PictureStore
import com.parallax.core.visual.VisualAdjustments
import com.parallax.player.di.ApplicationScope
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.parallax.core.audio.StereoMix
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** One thing to play. [videoId] is null for files opened from other apps that aren't in the library. */
data class QueueEntry(
    val uri: Uri,
    val title: String,
    val videoId: Long?,
    val startMs: Long? = null,
    val subtitleUri: Uri? = null,
    /** Set for a clip: playback moves on when this point is reached. */
    val endMs: Long? = null,
    /** Label shown for a clip, such as a scene's tag. */
    val clipLabel: String? = null,
)

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val selected: Boolean,
    val supported: Boolean,
)

data class DecoderStats(
    val decoderName: String? = null,
    val codecs: String? = null,
    val bitrate: Int? = null,
    val frameRate: Float? = null,
    val renderedFrames: Int = 0,
    val droppedFrames: Int = 0,
    val skippedFrames: Int = 0,
    val audioDecoderName: String? = null,
)

/**
 * What changes many times a second while playing. Kept apart from [PlaybackUiState] so screens
 * that only show titles and buttons don't redraw on every tick; read it only where it is shown.
 */
data class PlaybackProgress(
    val positionMs: Long = 0,
    val bufferedMs: Long = 0,
    val renderedFrames: Int = 0,
    val droppedFrames: Int = 0,
    val skippedFrames: Int = 0,
)

data class PlaybackUiState(
    val hasMedia: Boolean = false,
    val title: String = "",
    val videoId: Long? = null,
    val uri: Uri? = null,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = C.TIME_UNSET,
    val bufferedMs: Long = 0,
    val speed: Float = 1f,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffle: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val pixelRatio: Float = 1f,
    val queueIndex: Int = 0,
    val queueSize: Int = 0,
    val queueTitles: List<String> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
    val textDisabled: Boolean = false,
    val cues: List<Cue> = emptyList(),
    val error: String? = null,
    val abStartMs: Long? = null,
    val abEndMs: Long? = null,
    val sleepAtMs: Long? = null,
    val sleepAfterCurrent: Boolean = false,
    val frameRate: Float? = null,
    val decoder: DecoderStats = DecoderStats(),
    /** Playback DNA's orientation for this video: true portrait, false landscape, null no rule. */
    val dnaPortraitLock: Boolean? = null,
    /** Ids of the Playback DNA rules that apply to this video. */
    val dnaRules: List<Long> = emptyList(),
    /** Number of stretches this video skips (hidden scenes, or silence by a DNA rule). */
    val skipSpanCount: Int = 0,
    val clipEndMs: Long? = null,
    /** Display-only picture adjustments in use now. */
    val picture: VisualAdjustments = VisualAdjustments(),
    /** True when [picture] is remembered for this video rather than used for all videos. */
    val pictureRemembered: Boolean = false,
    /** True while the user holds to compare with the original picture. */
    val pictureCompare: Boolean = false,
) {
    val hasDuration: Boolean get() = durationMs != C.TIME_UNSET && durationMs > 0
    val hasNext: Boolean get() = queueIndex < queueSize - 1 || repeatMode == Player.REPEAT_MODE_ALL
    val hasPrevious: Boolean get() = queueIndex > 0
    val aspectRatio: Float
        get() = if (videoWidth > 0 && videoHeight > 0) videoWidth * pixelRatio / videoHeight else 16f / 9f
}

/**
 * The app-wide playback brain, independent of any screen. It drives the shared ExoPlayer,
 * publishes immutable UI state, and records history (resume points, Ghost Timeline ranges,
 * replay heat, sessions) when the user allows it.
 */
@Singleton
@OptIn(UnstableApi::class)
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val holder: PlayerHolder,
    private val db: ParallaxDatabase,
    private val library: LibraryRepository,
    private val pictureStore: PictureStore,
    settingsRepository: SettingsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val stateDao = db.videoStateDao()
    private val sessionDao = db.sessionDao()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    /** Position, buffer and frame counters, refreshed by the ticker. [state] holds them only as of the last player event. */
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val settings: StateFlow<AppSettings> =
        settingsRepository.settings.stateIn(appScope, SharingStarted.Eagerly, AppSettings())

    private var queue: List<QueueEntry> = emptyList()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var ticker: Job? = null
    private var listenerAttached = false
    private var displayedTracks: Tracks? = null
    private var audioOptions: List<TrackOption> = emptyList()
    private var textOptions: List<TrackOption> = emptyList()
    private var displayedQueue: List<QueueEntry>? = null
    private var queueTitles: List<String> = emptyList()

    /** Set by the video surface when it can capture frames (TextureView). */
    @Volatile var frameGrabber: (() -> Bitmap?)? = null
    @Volatile var tinyFrameGrabber: ((Int, Int) -> Bitmap?)? = null

    val player: ExoPlayer get() = holder.player

    /** The processed sound, for the spectrum and level meters. */
    val audioTap: AudioTapProcessor get() = holder.audioTap

    // History tracking for the current item.
    private var segmentStart: Long = -1
    private var lastTickPos: Long = 0
    private var lastTickWall: Long = 0
    private var sessionStartWall: Long = 0
    private var sessionStartPos: Long = 0
    private var sessionWatchedMs: Long = 0
    private var pendingRanges = mutableListOf<TimeRange>()
    private var lastFlushWall: Long = 0
    private var countedOpenFor: Int = -1
    private var historyEntry: QueueEntry? = null
    private var historyDurationMs: Long? = null

    // Scene Deck and Playback DNA for the current item.
    private var skipSpans: List<TimeSpan> = emptyList()
    private var skipCursor: Long = -1
    private var itemJob: Job? = null
    /** Speed from a restored checkpoint, applied once instead of the DNA speed. */
    private var restoreSpeed: Float? = null

    // Picture adjustments (display only; the file is never changed).
    private val visual = VisualEngine()
    private var pictureJob: Job? = null

    // Audio: in-app stereo mix, and the device's own equalizer and loudness effects.
    private val fx = AudioEffects()
    private val _audioFx = MutableStateFlow(AudioFxInfo())
    /** What the device's audio effects offer for the current session. */
    val audioFx: StateFlow<AudioFxInfo> = _audioFx.asStateFlow()

    init {
        appScope.launch(Dispatchers.Main) {
            settings.map { StereoMix(it.stereoBalance, it.stereoMono, it.stereoSwap) }.distinctUntilChanged()
                .collect { holder.stereoMix.mix = it }
        }
        appScope.launch(Dispatchers.Main) {
            settings.map { it.dynamicsMode to it.voiceFocus }.distinctUntilChanged()
                .collect { (mode, focus) -> holder.dynamics.mode = mode; holder.dynamics.voiceFocus = focus }
        }
        appScope.launch(Dispatchers.Main) {
            settings.map { it.audioDelayMs }.distinctUntilChanged().collect { ms ->
                val changed = holder.audioDelay.delayMs != ms
                holder.audioDelay.delayMs = ms
                // The delay is applied when the audio is flushed, so seek in place to use it now.
                if (changed && holder.isCreated && player.playbackState == Player.STATE_READY) player.seekTo(player.currentPosition)
            }
        }
        appScope.launch(Dispatchers.Main) {
            settings.map { Triple(it.eqEnabled, it.eqLevels, it.loudnessGainMb) }.distinctUntilChanged()
                .collect { (on, levels, gain) -> fx.apply(on, levels, gain) }
        }
    }

    private fun attachAudioEffects(sessionId: Int) {
        _audioFx.value = fx.attach(sessionId)
        val s = settings.value
        fx.apply(s.eqEnabled, s.eqLevels, s.loudnessGainMb)
    }

    /** Band levels of one of the device's equalizer presets, or null if it can't be read. */
    fun equalizerPresetLevels(index: Int): List<Int>? = fx.presetLevels(index)

    private val listener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) = attachAudioEffects(audioSessionId)

        override fun onEvents(player: Player, events: Player.Events) {
            publish()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startSession()
                startTicker()
            } else {
                closeSegment()
                endSession()
                flushHistory()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Close the books on the previous item before tracking the new one.
            val previous = historyEntry
            if (previous != null && (previous !== currentEntry() || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)) {
                closeSegment(endAt = lastTickPos)
                val completedByAuto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                flushHistory(previous, if (completedByAuto) historyDurationMs ?: lastTickPos else lastTickPos, historyDurationMs)
            }
            // A clip later in the queue starts at its own start point.
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                currentEntry()?.takeIf { it.endMs != null }?.startMs?.let { player.seekTo(it) }
            }
            onItemStarted()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                closeSegment()
                markCompleted(currentEntry())
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                // A seek ends the current watched stretch.
                closeSegment(endAt = oldPosition.positionMs)
                if (player.isPlaying) segmentStart = newPosition.positionMs
                lastTickPos = newPosition.positionMs
                lastTickWall = System.currentTimeMillis()
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(cues = cueGroup.cues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = describe(error)) }
        }

    }

    private val analytics = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime, decoderName: String,
            initializedTimestampMs: Long, initializationDurationMs: Long,
        ) {
            _state.update { it.copy(decoder = it.decoder.copy(decoderName = decoderName)) }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime, decoderName: String,
            initializedTimestampMs: Long, initializationDurationMs: Long,
        ) {
            _state.update { it.copy(decoder = it.decoder.copy(audioDecoderName = decoderName)) }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime, format: androidx.media3.common.Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            _state.update {
                it.copy(
                    frameRate = format.frameRate.takeIf { f -> f > 0 },
                    decoder = it.decoder.copy(
                        codecs = format.codecs ?: format.sampleMimeType,
                        bitrate = format.bitrate.takeIf { b -> b > 0 },
                        frameRate = format.frameRate.takeIf { f -> f > 0 },
                    ),
                )
            }
        }
    }

    private fun attach() {
        if (listenerAttached) return
        player.addListener(listener)
        player.addAnalyticsListener(analytics)
        listenerAttached = true
        attachAudioEffects(player.audioSessionId)
        connectSession()
    }

    /** Binds to the playback service so the media session, notification and background playback exist. */
    private fun connectSession() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync()
    }

    // region Queue

    suspend fun play(entries: List<QueueEntry>, startIndex: Int = 0) {
        if (entries.isEmpty()) return
        attach()
        // Playback Time Machine: keep the queue being replaced so it can be brought back.
        if (queue.isNotEmpty() && player.mediaItemCount > 0 && settings.value.timeMachine) saveCheckpoint(manual = false)
        val s = settings.value
        val index = startIndex.coerceIn(0, entries.lastIndex)
        val first = entries[index]
        val (withSubs, resumeAt, mediaItems) = withContext(Dispatchers.IO) {
            val resume = first.startMs ?: if (s.resumePlayback && first.videoId != null) {
                stateDao.get(first.videoId)?.takeIf { !it.completed }?.positionMs ?: 0L
            } else 0L
            // Batch subtitle lookups below SQLite's bind limit and retrieve only the needed fields.
            // A large folder should not need one Room round trip per video before playback opens.
            val ids = entries.mapNotNull { e -> e.videoId.takeIf { e.subtitleUri == null } }.distinct()
            val subtitles = ids.chunked(400).flatMap { stateDao.rememberedSubtitles(it) }
                .associate { it.videoId to it.subtitleUri }
            val prepared = entries.map { e ->
                val sub = if (e.subtitleUri == null) subtitles[e.videoId] else null
                if (sub == null) e else e.copy(subtitleUri = Uri.parse(sub))
            }
            // Subtitle MIME detection can call a document provider. Keep it off the UI thread.
            val mimeTypes = mutableMapOf<Uri, String>()
            Triple(prepared, resume, prepared.map { it.toMediaItem(mimeTypes) })
        }
        val firstPicture = withContext(Dispatchers.IO) { pictureFor(first.videoId) }
        queue = withSubs
        countedOpenFor = -1
        preparePictureChain(firstPicture.first)
        player.setMediaItems(mediaItems, index, resumeAt)
        player.prepare()
        player.playWhenReady = true
        clearAb()
        _state.update { it.copy(error = null) }
        onItemStarted()
        publish()
    }

    suspend fun playVideos(videos: List<LibraryVideo>, startIndex: Int = 0, startMs: Long? = null) {
        play(videos.mapIndexed { i, v ->
            QueueEntry(v.uri, v.title, v.id, startMs = if (i == startIndex) startMs else null)
        }, startIndex)
    }

    /** Plays a file handed over by another app (Open with / Share). */
    suspend fun playExternal(uri: Uri) {
        val name = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()
        } ?: uri.lastPathSegment ?: "Video"
        play(listOf(QueueEntry(uri, name.substringBeforeLast('.'), null)))
    }

    fun addToQueue(entry: QueueEntry, next: Boolean) {
        attach()
        if (player.mediaItemCount == 0) {
            appScope.launch(Dispatchers.Main) { play(listOf(entry)) }
            return
        }
        val at = if (next) player.currentMediaItemIndex + 1 else player.mediaItemCount
        queue = queue.toMutableList().apply { add(at.coerceAtMost(size), entry) }
        player.addMediaItem(at, entry.toMediaItem())
        publish()
    }

    fun removeFromQueue(index: Int) {
        if (index !in queue.indices || index == player.currentMediaItemIndex) return
        queue = queue.toMutableList().apply { removeAt(index) }
        player.removeMediaItem(index)
        publish()
    }

    fun skipToQueueIndex(index: Int) {
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, C.TIME_UNSET)
            player.play()
        }
    }

    private fun QueueEntry.toMediaItem(subtitleTypes: MutableMap<Uri, String>? = null): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(uri)
            .setMediaId(videoId?.toString() ?: uri.toString())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setDisplayTitle(title).build())
        subtitleUri?.let { sub ->
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(sub)
                        .setMimeType(subtitleTypes?.getOrPut(sub) { subtitleMime(sub) } ?: subtitleMime(sub))
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .setLabel(context.getString(com.parallax.player.R.string.subtitle_external))
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    private fun subtitleMime(uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        return when (name.substringAfterLast('.', "").lowercase()) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "dfxp", "xml" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    /** Attaches an external subtitle file to the current item and keeps the position. */
    suspend fun attachSubtitle(uri: Uri) {
        val index = player.currentMediaItemIndex
        val entry = queue.getOrNull(index) ?: return
        val updated = entry.copy(subtitleUri = uri, startMs = null)
        queue = queue.toMutableList().apply { set(index, updated) }
        entry.videoId?.let { id ->
            withContext(Dispatchers.IO) {
                db.withTransaction {
                    val s = stateDao.get(id) ?: VideoStateEntity(videoId = id)
                    stateDao.upsert(s.copy(subtitleUri = uri.toString()))
                }
            }
        }
        val pos = player.currentPosition
        val wasPlaying = player.playWhenReady
        player.replaceMediaItem(index, updated.toMediaItem())
        // Replacing an item with a new subtitle configuration re-prepares it; restore where we were.
        player.seekTo(index, pos)
        player.playWhenReady = wasPlaying
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
    }

    /** Saves the current queue, position and settings as a checkpoint. Returns false when nothing is playing. */
    fun saveCheckpoint(manual: Boolean, label: String? = null): Boolean {
        if (!holder.isCreated || queue.isEmpty()) return false
        // Private Space playback leaves no trace outside the vault.
        if (queue.any { it.uri.scheme == com.parallax.player.vault.VAULT_SCHEME }) return false
        val row = CheckpointEntity(
            createdAtMs = System.currentTimeMillis(),
            manual = manual,
            label = label ?: currentEntry()?.title.orEmpty(),
            queueJson = TimeMachine.encode(queue),
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition,
            speed = player.playbackParameters.speed,
            repeatMode = player.repeatMode,
            shuffle = player.shuffleModeEnabled,
        )
        appScope.launch(Dispatchers.IO) {
            val dao = db.checkpointDao()
            dao.upsert(row)
            dao.pruneAutomatic(TimeMachine.KEEP_AUTOMATIC)
        }
        return true
    }

    /** Restores a checkpoint exactly: queue, item, position, speed, repeat and shuffle. */
    suspend fun restoreCheckpoint(id: Long): Boolean {
        val row = withContext(Dispatchers.IO) { db.checkpointDao().get(id) } ?: return false
        val entries = TimeMachine.decode(row.queueJson)?.takeIf { it.isNotEmpty() } ?: return false
        val index = row.index.coerceIn(0, entries.lastIndex)
        restoreSpeed = row.speed
        play(entries.mapIndexed { i, e -> if (i == index) e.copy(startMs = row.positionMs) else e }, index)
        player.repeatMode = row.repeatMode
        player.shuffleModeEnabled = row.shuffle
        publish()
        return true
    }

    fun currentEntry(): QueueEntry? = queue.getOrNull(player.currentMediaItemIndex)

    // endregion

    // region Transport

    fun togglePlay() {
        if (!holder.isCreated) return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0)
            player.play()
        } else if (player.playWhenReady) player.pause() else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun pause() { if (holder.isCreated) player.pause() }

    /** The exact playback position now, between the published ticks. */
    fun positionNow(): Long = if (holder.isCreated) player.currentPosition else _state.value.positionMs
    fun play() { if (holder.isCreated) player.play() }

    fun seekTo(ms: Long) {
        if (!holder.isCreated) return
        val d = player.duration
        player.seekTo(if (d != C.TIME_UNSET) ms.coerceIn(0, d) else ms.coerceAtLeast(0))
        publish()
    }

    fun seekBy(deltaMs: Long) = seekTo(player.currentPosition + deltaMs)

    fun next() { if (holder.isCreated && player.hasNextMediaItem()) player.seekToNextMediaItem() }

    fun previous() {
        if (!holder.isCreated) return
        // Same convention as most players: restart first, then go back.
        if (player.currentPosition > 3_000 || !player.hasPreviousMediaItem()) player.seekTo(0)
        else player.seekToPreviousMediaItem()
    }

    /**
     * Steps one frame using exact seeking (the decoder re-decodes from the previous keyframe).
     * Uses the stream's frame rate when known, otherwise assumes 30 fps and says so in the UI.
     */
    fun stepFrame(forward: Boolean) {
        if (!holder.isCreated) return
        player.pause()
        val fps = _state.value.frameRate ?: 30f
        val frameMs = (1000f / fps).toLong().coerceAtLeast(1)
        player.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
        seekTo(player.currentPosition + if (forward) frameMs else -frameMs)
    }

    fun setSpeed(speed: Float, rememberForVideo: Boolean = false) {
        if (!holder.isCreated) return
        val s = speed.coerceIn(0.1f, 8f)
        player.playbackParameters = PlaybackParameters(s, 1f)
        if (rememberForVideo) {
            currentEntry()?.videoId?.let { id ->
                appScope.launch(Dispatchers.IO) {
                    db.withTransaction {
                        val st = stateDao.get(id) ?: VideoStateEntity(videoId = id)
                        stateDao.upsert(st.copy(preferredSpeed = s))
                    }
                }
            }
        }
        publish()
    }

    fun cycleRepeat() {
        if (!holder.isCreated) return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun toggleShuffle() { if (holder.isCreated) player.shuffleModeEnabled = !player.shuffleModeEnabled }

    fun setAbPoint() {
        val pos = player.currentPosition
        _state.update {
            when {
                it.abStartMs == null -> it.copy(abStartMs = pos, abEndMs = null)
                it.abEndMs == null && pos > it.abStartMs + 200 -> it.copy(abEndMs = pos)
                else -> it.copy(abStartMs = null, abEndMs = null)
            }
        }
    }

    fun clearAb() = _state.update { it.copy(abStartMs = null, abEndMs = null) }

    fun setSleepTimer(minutes: Int?) {
        _state.update { it.copy(sleepAtMs = minutes?.let { m -> System.currentTimeMillis() + m * 60_000L }, sleepAfterCurrent = false) }
        if (holder.isCreated) player.pauseAtEndOfMediaItems = false
        if (minutes != null) startTicker()
    }

    fun setSleepAfterCurrent(enabled: Boolean) {
        if (!holder.isCreated) return
        player.pauseAtEndOfMediaItems = enabled
        _state.update { it.copy(sleepAfterCurrent = enabled, sleepAtMs = null) }
    }

    fun selectTrack(type: Int, option: TrackOption?) {
        if (!holder.isCreated) return
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(type, true)
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(type, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        player.trackSelectionParameters = builder.build()
    }

    fun captureFrame(): Bitmap? = frameGrabber?.invoke()

    /** A very small copy of the picture on screen, for colour sampling. */
    fun captureTinyFrame(width: Int, height: Int): Bitmap? = tinyFrameGrabber?.invoke(width, height)

    fun clearError() = _state.update { it.copy(error = null) }

    /** Stops playback and empties the queue (closes the mini-player). */
    fun stop() {
        if (!holder.isCreated) return
        closeSegment()
        endSession()
        flushHistory()
        player.stop()
        player.clearMediaItems()
        queue = emptyList()
        _state.value = PlaybackUiState()
    }

    // endregion

    // region Picture

    /** Adjustments for a video: its remembered ones, else the ones used for all videos. */
    private suspend fun pictureFor(videoId: Long?): Pair<VisualAdjustments, Boolean> {
        val remembered = videoId?.let { pictureStore.forVideo(it) }
        return if (remembered != null) remembered to true else pictureStore.default() to false
    }

    /**
     * Called before a new queue is prepared. Installs the effect chain when the picture needs one,
     * and removes an unneeded chain so plain playback keeps its direct, cheaper path.
     */
    private fun preparePictureChain(a: VisualAdjustments) {
        val needsChain = !a.isNeutral
        val installed = visual.installedGamma != null
        if (needsChain && !visual.fitsInstalled(a)) {
            player.stop()
            player.setVideoEffects(visual.buildEffects(a))
        } else if (!needsChain && installed) {
            player.stop()
            player.setVideoEffects(emptyList())
            visual.markUninstalled()
            visual.update(a)
        } else {
            visual.update(a)
        }
    }

    /** Shows [a] now. A new chain needs the player reloaded at the same spot, which is brief. */
    private fun showPicture(a: VisualAdjustments, remembered: Boolean) {
        when {
            visual.fitsInstalled(a) -> visual.update(a)
            a.isNeutral && visual.installedGamma == null -> visual.update(a)
            else -> {
                val prepared = player.playbackState != Player.STATE_IDLE && player.mediaItemCount > 0
                val pos = player.currentPosition
                val index = player.currentMediaItemIndex
                val pwr = player.playWhenReady
                if (prepared) player.stop()
                player.setVideoEffects(visual.buildEffects(a))
                if (prepared) {
                    player.seekTo(index, pos)
                    player.prepare()
                    player.playWhenReady = pwr
                }
            }
        }
        _state.update { it.copy(picture = a, pictureRemembered = remembered, pictureCompare = false) }
    }

    /**
     * Changes the picture. With [persist] false the change is only shown (for a slider being
     * dragged); with true it is also saved, for this video if it has its own adjustments,
     * otherwise for all videos.
     */
    fun setPicture(a: VisualAdjustments, persist: Boolean = true) {
        if (!holder.isCreated) return
        val remembered = _state.value.pictureRemembered
        showPicture(a, remembered)
        if (!persist) return
        val id = _state.value.videoId
        appScope.launch(Dispatchers.IO) {
            if (remembered && id != null) pictureStore.rememberForVideo(id, a) else pictureStore.setDefault(a)
        }
    }

    /** Keeps the current adjustments for this video only, or goes back to the ones for all videos. */
    fun setPictureRemembered(remember: Boolean) {
        val id = _state.value.videoId ?: return
        val current = _state.value.picture
        appScope.launch(Dispatchers.Main) {
            if (remember) {
                withContext(Dispatchers.IO) { pictureStore.rememberForVideo(id, current) }
                _state.update { it.copy(pictureRemembered = true) }
            } else {
                val all = withContext(Dispatchers.IO) {
                    pictureStore.rememberForVideo(id, null)
                    pictureStore.default()
                }
                if (_state.value.videoId == id) showPicture(all, remembered = false)
            }
        }
    }

    /** While held, shows the original colours. A gamma change stays visible, because it is built into the chain. */
    fun setPictureCompare(on: Boolean) {
        val a = _state.value.picture
        if (visual.installedGamma != null) visual.update(if (on) VisualAdjustments(gamma = a.gamma) else a)
        _state.update { it.copy(pictureCompare = on) }
    }

    // endregion

    // region State publishing

    private fun publish() {
        if (!holder.isCreated) return
        val p = player
        val entry = currentEntry()
        val tracks = p.currentTracks
        if (displayedTracks != tracks) {
            displayedTracks = tracks
            audioOptions = trackOptions(tracks, C.TRACK_TYPE_AUDIO)
            textOptions = trackOptions(tracks, C.TRACK_TYPE_TEXT)
        }
        if (displayedQueue !== queue) {
            displayedQueue = queue
            queueTitles = queue.map { it.title }
        }
        _state.update { old ->
            old.copy(
                hasMedia = p.mediaItemCount > 0,
                title = entry?.title ?: p.mediaMetadata.title?.toString().orEmpty(),
                videoId = entry?.videoId,
                uri = entry?.uri,
                isPlaying = p.isPlaying,
                playWhenReady = p.playWhenReady,
                isBuffering = p.playbackState == Player.STATE_BUFFERING,
                isEnded = p.playbackState == Player.STATE_ENDED,
                positionMs = p.currentPosition,
                durationMs = p.duration,
                bufferedMs = p.bufferedPosition,
                speed = p.playbackParameters.speed,
                repeatMode = p.repeatMode,
                shuffle = p.shuffleModeEnabled,
                videoWidth = p.videoSize.width,
                videoHeight = p.videoSize.height,
                pixelRatio = p.videoSize.pixelWidthHeightRatio,
                queueIndex = p.currentMediaItemIndex,
                queueSize = p.mediaItemCount,
                queueTitles = queueTitles,
                audioTracks = audioOptions,
                textTracks = textOptions,
                textDisabled = p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT),
            )
        }
        publishProgress()
    }

    private fun trackOptions(tracks: Tracks, type: Int): List<TrackOption> {
        val out = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != type) return@forEachIndexed
            for (ti in 0 until group.length) {
                val f = group.getTrackFormat(ti)
                val parts = listOfNotNull(
                    f.label,
                    f.language?.let { java.util.Locale.forLanguageTag(it).displayLanguage.takeIf { l -> l.isNotBlank() } ?: it },
                    if (type == C.TRACK_TYPE_AUDIO && f.channelCount > 0) "${f.channelCount}ch" else null,
                    f.sampleMimeType?.substringAfter('/')?.uppercase(),
                ).distinct()
                out += TrackOption(
                    groupIndex = gi,
                    trackIndex = ti,
                    label = parts.joinToString(" · ").ifBlank { "Track ${out.size + 1}" },
                    language = f.language,
                    selected = group.isTrackSelected(ti),
                    supported = group.isTrackSupported(ti),
                )
            }
        }
        return out
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = appScope.launch(Dispatchers.Main) {
            while (isActive) {
                if (!holder.isCreated) break
                tick()
                val s = _state.value
                if (!player.isPlaying && s.sleepAtMs == null) break
                delay(if (player.isPlaying) 250 else 1000)
            }
        }
    }

    private fun tick() {
        val pos = player.currentPosition
        player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { historyDurationMs = it }
        val now = System.currentTimeMillis()
        val s = _state.value

        // A-B repeat.
        if (s.abStartMs != null && s.abEndMs != null && pos >= s.abEndMs) {
            player.seekTo(s.abStartMs)
        }
        // Clip end (Scene Deck, Temporal Playlists).
        val clipEnd = currentEntry()?.endMs
        if (clipEnd != null && pos >= clipEnd && player.isPlaying) {
            if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.pause()
        }
        // Skip hidden scenes and DNA silences, only when playback runs into them, never after a seek.
        if (player.isPlaying && skipSpans.isNotEmpty() && skipCursor >= 0) {
            val span = skipSpans.firstOrNull { it.startMs in (skipCursor + 1)..pos || (skipCursor == 0L && pos in it) }
            if (span != null && span.endMs > pos + 250) {
                player.seekTo(span.endMs)
                skipCursor = span.endMs
            } else skipCursor = pos
        } else if (player.isPlaying) skipCursor = pos
        // Sleep timer.
        if (s.sleepAtMs != null && now >= s.sleepAtMs) {
            player.pause()
            _state.update { it.copy(sleepAtMs = null) }
        }

        if (player.isPlaying) {
            if (segmentStart < 0) segmentStart = pos
            val expected = lastTickPos + ((now - lastTickWall) * player.playbackParameters.speed).toLong()
            if (lastTickWall > 0 && abs(pos - expected) > 2_000) {
                // Jumped without a seek event (e.g. repeat-one restart): close the old stretch.
                closeSegment(endAt = lastTickPos)
                segmentStart = pos
            }
            if (lastTickWall > 0) sessionWatchedMs += (now - lastTickWall).coerceIn(0, 2_000)
            if (now - lastFlushWall > 10_000) {
                closeSegment(endAt = pos)
                segmentStart = pos
                flushHistory()
            }
        }
        lastTickPos = pos
        lastTickWall = now
        publishProgress()
    }

    /** The cheap per-tick update: only the numbers that move while playing. */
    private fun publishProgress() {
        if (!holder.isCreated) return
        val p = player
        val counters = p.videoDecoderCounters
        val next = PlaybackProgress(
            positionMs = p.currentPosition,
            bufferedMs = p.bufferedPosition,
            renderedFrames = counters?.renderedOutputBufferCount ?: 0,
            droppedFrames = counters?.droppedBufferCount ?: 0,
            skippedFrames = counters?.skippedOutputBufferCount ?: 0,
        )
        if (next != _progress.value) _progress.value = next
    }

    // endregion

    // region History

    private fun onItemStarted() {
        lastTickWall = 0
        segmentStart = -1
        pendingRanges.clear()
        val entry = currentEntry() ?: return
        historyEntry = entry
        historyDurationMs = null
        val index = player.currentMediaItemIndex
        skipSpans = emptyList()
        skipCursor = if ((entry.startMs ?: 0L) == 0L) 0 else -1
        _state.update { it.copy(dnaPortraitLock = null, dnaRules = emptyList(), skipSpanCount = 0, clipEndMs = entry.endMs) }
        pictureJob?.cancel()
        pictureJob = appScope.launch(Dispatchers.Main) {
            val (picture, remembered) = withContext(Dispatchers.IO) { pictureFor(entry.videoId) }
            if (currentEntry()?.uri != entry.uri) return@launch
            showPicture(picture, remembered)
        }
        // Playback DNA: a speed remembered for this video wins; then category rules; then the default.
        itemJob?.cancel()
        itemJob = entry.videoId?.let { id ->
            appScope.launch(Dispatchers.Main) {
                val s = settings.value
                val setup = withContext(Dispatchers.IO) { itemSetup(id, s) }
                if (currentEntry()?.videoId != id) return@launch
                val restored = restoreSpeed
                restoreSpeed = null
                player.playbackParameters = PlaybackParameters(restored ?: setup.dna.speed ?: s.defaultSpeed, 1f)
                setup.dna.subtitlesOn?.let { on ->
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !on).build()
                }
                skipSpans = setup.skips
                if (skipCursor < 0) skipCursor = player.currentPosition
                _state.update {
                    it.copy(dnaPortraitLock = setup.dna.portraitLock, dnaRules = setup.dna.fromRules, skipSpanCount = setup.skips.size)
                }
            }
        }
        if (countedOpenFor != index && settings.value.historyEnabled) {
            countedOpenFor = index
            entry.videoId?.let { id ->
                appScope.launch(Dispatchers.IO) {
                    db.withTransaction {
                        val st = stateDao.get(id) ?: VideoStateEntity(videoId = id)
                        stateDao.upsert(st.copy(watchCount = st.watchCount + 1, lastWatchedMs = System.currentTimeMillis()))
                    }
                }
            }
        }
    }

    private class ItemSetup(val dna: ResolvedDna, val skips: List<TimeSpan>)

    private suspend fun itemSetup(id: Long, s: AppSettings): ItemSetup {
        val st = stateDao.get(id)
        val facts = library.get(id)?.facts
        val rules = db.dnaRuleDao().all().mapNotNull { it.toRule() }
        val dna = if (facts != null) PlaybackDna.resolve(facts, rules, st?.preferredSpeed)
        else ResolvedDna(speed = st?.preferredSpeed)
        val skips = ArrayList<TimeSpan>()
        if (s.skipHiddenScenes) db.sceneEditDao().hidden(id).forEach { skips += TimeSpan(it.sceneStartMs, it.sceneEndMs) }
        if (dna.skipSilence == true) {
            db.analysisDao().get(id)?.data?.let { AnalysisCodec.decode(it) }?.let { a -> skips += Analysis.silences(a) }
        }
        return ItemSetup(dna, merge(skips))
    }

    private fun merge(spans: List<TimeSpan>): List<TimeSpan> {
        val sorted = spans.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        val out = ArrayList<TimeSpan>()
        for (sp in sorted) {
            val last = out.lastOrNull()
            if (last != null && sp.startMs <= last.endMs) out[out.lastIndex] = TimeSpan(last.startMs, maxOf(last.endMs, sp.endMs))
            else out += sp
        }
        return out
    }

    private fun closeSegment(endAt: Long = if (holder.isCreated) player.currentPosition else 0) {
        if (segmentStart >= 0 && endAt > segmentStart) pendingRanges += TimeRange(segmentStart, endAt)
        segmentStart = -1
    }

    private fun startSession() {
        sessionStartWall = System.currentTimeMillis()
        sessionStartPos = player.currentPosition
        sessionWatchedMs = 0
        lastTickWall = 0
    }

    private fun endSession() {
        val id = currentEntry()?.videoId ?: return
        if (!settings.value.historyEnabled || sessionStartWall == 0L || sessionWatchedMs < 2_000) {
            sessionStartWall = 0
            return
        }
        val session = PlaybackSessionEntity(
            videoId = id,
            startedAtMs = sessionStartWall,
            endedAtMs = System.currentTimeMillis(),
            watchedMs = sessionWatchedMs,
            startPositionMs = sessionStartPos,
            endPositionMs = player.currentPosition,
            speed = player.playbackParameters.speed,
        )
        sessionStartWall = 0
        appScope.launch(Dispatchers.IO) { sessionDao.insert(session) }
    }

    /** Persists resume position, Ghost Timeline ranges and replay heat for the current item. */
    private fun flushHistory() {
        if (!holder.isCreated) return
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        if (duration != null) historyDurationMs = duration
        flushHistory(currentEntry() ?: return, player.currentPosition, duration)
    }

    private fun flushHistory(entry: QueueEntry, pos: Long, duration: Long?) {
        lastFlushWall = System.currentTimeMillis()
        val id = entry.videoId ?: return
        val ranges = pendingRanges.toList()
        pendingRanges.clear()
        val s = settings.value
        val watchedMs = ranges.sumOf { it.lengthMs }
        appScope.launch(Dispatchers.IO) {
            db.withTransaction {
                val st = stateDao.get(id) ?: VideoStateEntity(videoId = id)
                val completed = duration != null && pos >= duration * s.completionThreshold
                var next = st.copy(
                    positionMs = if (completed) 0 else pos,
                    completed = st.completed || completed,
                    lastWatchedMs = System.currentTimeMillis(),
                )
                if (s.historyEnabled && ranges.isNotEmpty()) {
                    val merged = WatchRanges.merge(WatchRanges.decode(st.watchedRanges) + ranges)
                    var heat = ReplayHeat.decode(st.replayHeat)
                    if (duration != null) ranges.forEach { heat = ReplayHeat.record(heat, it, duration) }
                    next = next.copy(
                        watchedRanges = WatchRanges.encode(merged),
                        replayHeat = ReplayHeat.encode(heat),
                        totalWatchMs = st.totalWatchMs + watchedMs,
                    )
                }
                if (!s.resumePlayback) next = next.copy(positionMs = 0)
                stateDao.upsert(next)
            }
        }
    }

    private fun markCompleted(entry: QueueEntry?) {
        val id = entry?.videoId ?: return
        flushHistory()
        appScope.launch(Dispatchers.IO) {
            db.withTransaction {
                val st = stateDao.get(id) ?: VideoStateEntity(videoId = id)
                stateDao.upsert(st.copy(completed = true, positionMs = 0))
            }
        }
    }

    // endregion

    private fun describe(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED -> "This device has no decoder that can open this video's format."
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "The video's format or resolution is beyond what this device's decoders support."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> "The file's container is damaged or not supported."
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "The file is no longer there. It may have been moved or deleted."
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "PARALLAX no longer has permission to read this file."
        else -> "Playback failed (${e.errorCodeName})."
    }
}
