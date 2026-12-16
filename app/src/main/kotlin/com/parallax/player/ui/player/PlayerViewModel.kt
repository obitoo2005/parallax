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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Parsed external subtitles for the Dialogue Navigator. Embedded tracks aren't exposed as a full list by the player. */
data class DialogueState(val fileName: String? = null, val cues: List<SubtitleCue> = emptyList(), val error: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val controller: PlayerController,
    private val settingsRepository: SettingsRepository,
    library: LibraryRepository,
    private val moments: MomentsRepository,
    private val pictureStore: PictureStore,
) : ViewModel() {

    val picturePresets: StateFlow<List<VisualCodec.Preset>> =
        pictureStore.presets.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun savePicturePreset(name: String, a: VisualAdjustments) {
        viewModelScope.launch { pictureStore.savePreset(name, a) }
    }

    fun deletePicturePreset(name: String) {
        viewModelScope.launch { pictureStore.deletePreset(name) }
    }

    val state: StateFlow<PlaybackUiState> = controller.state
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
    val dialogue: StateFlow<DialogueState> = _dialogue.asStateFlow()

    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow: Flow<String> = messages.receiveAsFlow()

    init {
        // Re-read the remembered subtitle file whenever the current item changes.
        viewModelScope.launch {
            state.map { it.uri }.distinctUntilChanged().collect {
                val sub = controller.currentEntry()?.subtitleUri
                if (sub != null) parseDialogue(sub) else _dialogue.value = DialogueState()
            }
        }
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
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    ?: error("unreadable")
                val format = SubtitleParser.detect(name, text)
                DialogueState(name, SubtitleParser.parse(text, format))
            }.getOrElse { DialogueState(error = context.getString(R.string.dialogue_unreadable)) }
        }
        _dialogue.value = result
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
        val excerpt = s.cues.mapNotNull { it.text?.toString() }.joinToString("\n").takeIf { it.isNotBlank() }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            moments.create(
                MomentEntity(
                    videoId = id,
                    videoUri = uri.toString(),
                    videoTitle = s.title,
                    startMs = s.positionMs,
                    title = excerpt?.lineSequence()?.firstOrNull()?.take(60)
                        ?: context.getString(R.string.moment_default_title, com.parallax.core.format.Formatters.duration(s.positionMs)),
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
