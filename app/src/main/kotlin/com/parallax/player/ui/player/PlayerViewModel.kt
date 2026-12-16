package com.parallax.player.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.subtitle.SubtitleCue
import com.parallax.core.subtitle.SubtitleParser
import com.parallax.core.timeline.TimeRange
import com.parallax.core.timeline.WatchRanges
import com.parallax.player.R
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.MomentsRepository
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.SettingsRepository
import com.parallax.player.data.settings.PictureStore
import com.parallax.core.visual.VisualAdjustments
import com.parallax.core.visual.VisualCodec
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.TrackOption
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import com.parallax.core.subtitle.SubtitleTools
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Parsed external subtitles for the Dialogue Navigator. Embedded tracks aren't exposed as a full list by the player. */
data class DialogueState(val fileName: String? = null, val cues: List<SubtitleCue> = emptyList(), val error: String? = null)

/**
 * Subtitle laboratory settings for the current video. Delay and speed correction need a loaded
 * subtitle file, because the player gives no full list of an embedded track's lines.
 */
data class SubtitleLab(
    val delayMs: Long = 0,
    val speedFactor: Double = 1.0,
    val secondaryName: String? = null,
    val secondaryCues: List<SubtitleCue> = emptyList(),
    val secondaryError: String? = null,
    val pauseAtLineEnd: Boolean = false,
) {
    val adjusted: Boolean get() = delayMs != 0L || speedFactor != 1.0
}

/** What the subtitle overlay shows now: the main line(s) and the second subtitle's line(s). */
data class OverlayText(val primary: String = "", val secondary: String = "")

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val controller: PlayerController,
    private val settingsRepository: SettingsRepository,
    library: LibraryRepository,
    private val moments: MomentsRepository,
    private val pictureStore: PictureStore,
    val shadowRoom: com.parallax.player.playback.ShadowRoom,
) : ViewModel() {

    val shadow: StateFlow<com.parallax.player.playback.ShadowSession?> = shadowRoom.session

    fun enterShadowRoom() {
        val s = settings.value
        shadowRoom.enter(s.shadowDnd, s.shadowHeadphonesOnly) { controller.pause() }
    }

    fun leaveShadowRoom() = shadowRoom.leave()

    override fun onCleared() {
        // Leaving the player ends the session and puts Do Not Disturb back.
        shadowRoom.leave()
    }

    val picturePresets: StateFlow<List<VisualCodec.Preset>> =
        pictureStore.presets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun savePicturePreset(name: String, a: VisualAdjustments) {
        viewModelScope.launch { pictureStore.savePreset(name, a) }
    }

    fun deletePicturePreset(name: String) {
        viewModelScope.launch { pictureStore.deletePreset(name) }
    }

    val state: StateFlow<PlaybackUiState> = controller.state
    val progress: StateFlow<com.parallax.player.playback.PlaybackProgress> = controller.progress
    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val videoId = state.map { it.videoId }.distinctUntilChanged()

    val videoMoments: StateFlow<List<MomentEntity>> = videoId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else moments.forVideo(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val watched: StateFlow<List<TimeRange>> = videoId
        .flatMapLatest { id -> if (id == null) flowOf(null) else library.observe(id) }
        .map { v -> WatchRanges.decode(v?.state?.watchedRanges) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _dialogue = MutableStateFlow(DialogueState())
    private val _lab = MutableStateFlow(SubtitleLab())
    val lab: StateFlow<SubtitleLab> = _lab.asStateFlow()

    /** The loaded subtitle file with the lab's delay and speed correction applied. */
    val dialogue: StateFlow<DialogueState> = combine(_dialogue, _lab) { d, l ->
        if (l.adjusted) d.copy(cues = SubtitleTools.adjust(d.cues, l.delayMs, l.speedFactor)) else d
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DialogueState())

    private val _overlay = MutableStateFlow(OverlayText())
    val overlay: StateFlow<OverlayText> = _overlay.asStateFlow()

    /** Where the line now on screen began, for "repeat line". Works for embedded tracks too. */
    private var lineStartMs: Long? = null
    private var lastLine: String = ""

    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow: Flow<String> = messages.receiveAsFlow()

    fun showMessage(text: String) { messages.trySend(text) }

    init {
        // Re-read the remembered subtitle file whenever the current item changes.
        viewModelScope.launch {
            state.map { it.uri }.distinctUntilChanged().collect {
                // Delay, speed and the second subtitle belong to one video.
                _lab.value = SubtitleLab(pauseAtLineEnd = _lab.value.pauseAtLineEnd)
                val sub = controller.currentEntry()?.subtitleUri
                if (sub != null) parseDialogue(sub) else _dialogue.value = DialogueState()
            }
        }
        // Subtitle overlay clock: follows the exact position so shifted lines appear on time.
        viewModelScope.launch {
            while (isActive) {
                val st = state.value
                val lab = _lab.value
                val pos = controller.positionNow()
                val trackShown = !st.textDisabled && st.textTracks.any { it.selected }
                val fileCues = dialogue.value.cues
                val primary = when {
                    !trackShown -> ""
                    lab.adjusted && fileCues.isNotEmpty() -> SubtitleTools.activeCues(fileCues, pos).joinToString("\n") { it.plainText.trim() }
                    else -> st.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
                }
                val secondary = if (lab.secondaryCues.isEmpty()) ""
                else SubtitleTools.activeCues(lab.secondaryCues, pos).joinToString("\n") { it.plainText.trim() }
                if (primary != lastLine) {
                    if (lab.pauseAtLineEnd && lastLine.isNotEmpty() && st.isPlaying) controller.pause()
                    if (primary.isNotEmpty()) lineStartMs = pos
                    lastLine = primary
                }
                val next = OverlayText(primary, secondary)
                if (next != _overlay.value) _overlay.value = next
                // Fast only while there are lines to follow; otherwise a slow check is enough.
                val following = trackShown || lab.secondaryCues.isNotEmpty()
                delay(if (st.isPlaying && following) 40 else 250)
            }
        }
    }

    fun setSubtitleDelay(ms: Long) = _lab.update { it.copy(delayMs = ms.coerceIn(-600_000, 600_000)) }
    fun setSubtitleSpeed(factor: Double) = _lab.update { it.copy(speedFactor = factor) }
    fun setPauseAtLineEnd(on: Boolean) = _lab.update { it.copy(pauseAtLineEnd = on) }

    /** Goes back to where the current (or last shown) line began. */
    fun repeatLine() {
        val start = lineStartMs ?: return
        controller.seekTo((start - 100).coerceAtLeast(0))
        controller.play()
    }

    /** Copies the line on screen, or the last one shown. */
    fun copyLine() {
        val text = _overlay.value.primary.ifEmpty { lastCopyable }
        if (text.isEmpty()) { messages.trySend(context.getString(R.string.sublab_nothing_to_copy)); return }
        val cm = context.getSystemService(android.content.ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(android.content.ClipData.newPlainText(context.getString(R.string.sublab_clip_label), text))
        messages.trySend(context.getString(R.string.sublab_copied))
    }

    private val lastCopyable: String get() = lastLine

    fun loadSecondarySubtitle(uri: Uri) {
        viewModelScope.launch {
            val parsed = readSubtitle(uri)
            _lab.update {
                if (parsed == null) it.copy(secondaryError = context.getString(R.string.dialogue_unreadable))
                else it.copy(secondaryName = parsed.first, secondaryCues = parsed.second, secondaryError = null)
            }
        }
    }

    fun clearSecondarySubtitle() = _lab.update { it.copy(secondaryName = null, secondaryCues = emptyList(), secondaryError = null) }

    /** Writes the adjusted lines to a new file the user picked. The original file is left as it was. */
    fun exportAdjusted(uri: Uri) {
        val cues = dialogue.value.cues
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(SubtitleTools.toSrt(cues).toByteArray()) } ?: error("no stream")
                }.isSuccess
            }
            messages.send(context.getString(if (ok) R.string.sublab_exported else R.string.sublab_export_failed))
        }
    }

    private suspend fun readSubtitle(uri: Uri): Pair<String?, List<SubtitleCue>>? = withContext(Dispatchers.IO) {
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("unreadable")
            name to SubtitleParser.parse(text, SubtitleParser.detect(name, text))
        }.getOrNull()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun loadSubtitle(uri: Uri) {
        viewModelScope.launch {
            // Keep access across restarts so the file can be re-attached next time.
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            controller.attachSubtitle(uri)
            parseDialogue(uri)
        }
    }

    private suspend fun parseDialogue(uri: Uri) {
        _dialogue.value = readSubtitle(uri)?.let { (name, cues) -> DialogueState(name, cues) }
            ?: DialogueState(error = context.getString(R.string.dialogue_unreadable))
    }

    fun saveMoment(accentColor: Int) {
        val s = state.value
        val id = s.videoId
        val uri = s.uri
        if (id == null || uri == null) {
            messages.trySend(context.getString(R.string.moment_needs_library))
            return
        }
        val frame = controller.captureFrame()
        val at = controller.positionNow()
        val excerpt = s.cues.mapNotNull { it.text?.toString() }.joinToString("\n").takeIf { it.isNotBlank() }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            moments.create(
                MomentEntity(
                    videoId = id,
                    videoUri = uri.toString(),
                    videoTitle = s.title,
                    startMs = at,
                    title = excerpt?.lineSequence()?.firstOrNull()?.take(60)
                        ?: context.getString(R.string.moment_default_title, com.parallax.core.format.Formatters.duration(at)),
                    color = accentColor,
                    subtitleExcerpt = excerpt,
                    playbackSpeed = s.speed,
                    createdAtMs = now,
                ),
                frame,
            )
            messages.send(context.getString(if (frame == null) R.string.moment_saved_no_frame else R.string.moment_saved))
        }
    }

    fun selectTrack(type: Int, option: TrackOption?) = controller.selectTrack(type, option)
}
