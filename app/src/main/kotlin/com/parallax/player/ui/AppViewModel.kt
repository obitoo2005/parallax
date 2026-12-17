package com.parallax.player.ui

import com.parallax.player.work.AnalysisScheduler
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.command.Command
import com.parallax.core.command.CommandParser
import com.parallax.core.command.ControlModeName
import com.parallax.core.command.Destination
import com.parallax.core.discover.SurpriseMe
import com.parallax.core.discover.SurpriseRules
import com.parallax.core.query.LibraryQuery
import com.parallax.core.query.LibraryQueryEngine
import com.parallax.player.R
import com.parallax.player.data.media.MediaAccess
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.ScanState
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.ControlMode
import com.parallax.player.data.settings.SettingsRepository
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.PlayerController
import com.parallax.player.ui.navigation.UiRequests
import com.parallax.player.ui.theme.Palettes
import com.parallax.player.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

/** What the root UI should do after an intent or a command. */
sealed interface AppEvent {
    data object OpenPlayer : AppEvent
    data class Navigate(val destination: Destination) : AppEvent
    data class Message(val text: String) : AppEvent
}

@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    /** Shared with the mini player, which shows the playing video live. */
    val controller: PlayerController,
    private val requests: UiRequests,
    private val moments: com.parallax.player.data.repo.MomentsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val access: StateFlow<MediaAccess> = library.access
    val scanState: StateFlow<ScanState> = library.scanState
    val playback: StateFlow<PlaybackUiState> = controller.state
    val progress: StateFlow<com.parallax.player.playback.PlaybackProgress> = controller.progress
    /** Only whether something is loaded, so the app frame doesn't redraw on every player event. */
    val hasMedia: StateFlow<Boolean> = controller.state.map { it.hasMedia }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val events = Channel<AppEvent>(Channel.BUFFERED)
    val eventFlow: Flow<AppEvent> = events.receiveAsFlow()

    private val parser = CommandParser(Palettes.spokenNames)

    init {
        library.startObservingMediaStore()
        WorkScheduler.schedulePeriodicScan(context)
        refreshLibrary()
        viewModelScope.launch {
            settingsRepository.settings.map { it.analyzeInBackground }.distinctUntilChanged()
                .collect { AnalysisScheduler.apply(context, it) }
        }
    }

    /** Called on start and after the permission dialog: re-reads access and rescans. */
    fun refreshLibrary() {
        library.refreshAccess()
        viewModelScope.launch {
            library.scan()
            WorkScheduler.enqueueProbe(context)
        }
    }

    fun handleExternal(uri: Uri) {
        viewModelScope.launch {
            val known = library.findByUri(uri)
            if (known != null) controller.playVideos(listOf(known)) else controller.playExternal(uri)
            events.send(AppEvent.OpenPlayer)
        }
    }

    fun resumeLast() {
        viewModelScope.launch {
            val videos = library.videos.first()
            val last = videos.filter { it.facts.lastWatchedMs != null }.maxByOrNull { it.facts.lastWatchedMs ?: 0 }
            if (last == null) {
                events.send(AppEvent.Message(context.getString(R.string.msg_nothing_to_resume)))
            } else {
                controller.playVideos(listOf(last))
                events.send(AppEvent.OpenPlayer)
            }
        }
    }

    fun surpriseMe() {
        viewModelScope.launch {
            val videos = library.videos.first()
            val pick = SurpriseMe.pick(videos.map { it.facts }, SurpriseRules(), System.currentTimeMillis())
            val video = pick?.let { p -> videos.firstOrNull { it.id == p.id } }
            if (video == null) {
                events.send(AppEvent.Message(context.getString(R.string.msg_library_empty_for_surprise)))
            } else {
                controller.playVideos(listOf(video))
                events.send(AppEvent.OpenPlayer)
            }
        }
    }

    /** Runs a command typed into the command palette. Every branch acts on real data. */
    fun runCommand(text: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            when (val cmd = parser.parse(text, now, startOfToday)) {
                is Command.Navigate -> events.send(AppEvent.Navigate(cmd.destination))
                is Command.SurpriseMe -> surpriseMe()
                is Command.Rescan -> {
                    refreshLibrary()
                    events.send(AppEvent.Message(context.getString(R.string.msg_rescanning)))
                }
                is Command.SetTheme -> {
                    settingsRepository.update { it.copy(themeKey = cmd.themeKey) }
                    events.send(AppEvent.Message(context.getString(R.string.msg_theme_set, Palettes.byKey(cmd.themeKey).name)))
                }
                is Command.SetControlMode -> {
                    val mode = when (cmd.mode) {
                        ControlModeName.MINIMAL -> ControlMode.MINIMAL
                        ControlModeName.CINEMA -> ControlMode.CINEMA
                        ControlModeName.PRECISION -> ControlMode.PRECISION
                        ControlModeName.STANDARD -> ControlMode.STANDARD
                    }
                    settingsRepository.update { it.copy(controlMode = mode) }
                    events.send(AppEvent.Message(context.getString(R.string.msg_control_mode_set)))
                }
                is Command.OpenStudioTool -> {
                    requests.openStudioTool(cmd.tool, controller.state.value.videoId)
                    events.send(AppEvent.Navigate(Destination.STUDIO))
                }
                is Command.Resume -> resumeMatching(cmd)
                is Command.PlayFirst -> playFirst(LibraryQuery(cmd.filter, cmd.sort), cmd.description)
                is Command.ShowLibrary -> {
                    requests.showInLibrary(LibraryQuery(cmd.filter, cmd.sort ?: com.parallax.core.query.SortOrder()), cmd.description)
                    events.send(AppEvent.Navigate(Destination.LIBRARY))
                }
                is Command.Unknown -> {
                    // Fall back to a plain name search, which is honest about what it does.
                    requests.showInLibrary(
                        LibraryQuery(com.parallax.core.query.LibraryFilter(text = text.trim())),
                        context.getString(R.string.msg_name_search, text.trim()),
                    )
                    events.send(AppEvent.Navigate(Destination.LIBRARY))
                }
            }
        }
    }

    private suspend fun resumeMatching(cmd: Command.Resume) {
        val videos = library.videos.first()
        val since = cmd.watchedSinceMs
        val before = cmd.watchedBeforeMs
        val match = videos.filter { v ->
            val last = v.facts.lastWatchedMs ?: return@filter false
            !v.facts.completed && (since == null || last >= since) && (before == null || last < before)
        }.maxByOrNull { it.facts.lastWatchedMs ?: 0 }
        if (match == null) {
            events.send(AppEvent.Message(context.getString(R.string.msg_nothing_to_resume)))
        } else {
            controller.playVideos(listOf(match))
            events.send(AppEvent.OpenPlayer)
        }
    }

    private suspend fun playFirst(query: LibraryQuery, description: String) {
        val videos = library.videos.first()
        val byId = videos.associateBy { it.id }
        val result = LibraryQueryEngine.apply(videos.map { it.facts }, query, System.currentTimeMillis()).mapNotNull { byId[it.id] }
        if (result.isEmpty()) {
            events.send(AppEvent.Message(context.getString(R.string.msg_no_match, description)))
            return
        }
        controller.playVideos(result.take(200), 0)
        events.send(AppEvent.OpenPlayer)
    }

    fun play(videos: List<LibraryVideo>, index: Int) {
        viewModelScope.launch {
            controller.playVideos(videos, index)
            events.send(AppEvent.OpenPlayer)
        }
    }

    fun requestOpenPlayer() {
        viewModelScope.launch { if (controller.state.value.hasMedia) events.send(AppEvent.OpenPlayer) }
    }

    fun togglePlay() = controller.togglePlay()
    fun next() = controller.next()
    fun closePlayback() = controller.stop()

    // Video actions sheet

    fun playNext(video: LibraryVideo) = enqueue(video, next = true, R.string.msg_play_next)
    fun addToQueue(video: LibraryVideo) = enqueue(video, next = false, R.string.msg_added_to_queue)

    private fun enqueue(video: LibraryVideo, next: Boolean, message: Int) {
        controller.addToQueue(com.parallax.player.playback.QueueEntry(video.uri, video.title, video.id), next)
        viewModelScope.launch { events.send(AppEvent.Message(context.getString(message, video.title))) }
    }

    fun setFavorite(video: LibraryVideo, favorite: Boolean) {
        viewModelScope.launch {
            library.setFavorite(video.id, favorite)
            events.send(AppEvent.Message(context.getString(if (favorite) R.string.msg_favorited else R.string.msg_unfavorited)))
        }
    }

    /** Several picked videos at once, with one message instead of one per video. */
    fun addAllToQueue(videos: List<LibraryVideo>) {
        videos.forEach { controller.addToQueue(com.parallax.player.playback.QueueEntry(it.uri, it.title, it.id), false) }
        viewModelScope.launch {
            events.send(AppEvent.Message(context.resources.getQuantityString(R.plurals.msg_added_many_to_queue, videos.size, videos.size)))
        }
    }

    fun setFavoriteAll(videos: List<LibraryVideo>, favorite: Boolean) {
        viewModelScope.launch {
            videos.forEach { library.setFavorite(it.id, favorite) }
            events.send(AppEvent.Message(context.getString(if (favorite) R.string.msg_favorited else R.string.msg_unfavorited)))
        }
    }

    fun rename(video: LibraryVideo, title: String?) {
        viewModelScope.launch { library.setCustomTitle(video.id, title) }
    }

    /** Saves a Moment at the resume point (or the start), with that frame read from the file. */
    fun addMoment(video: LibraryVideo) {
        viewModelScope.launch {
            val at = video.facts.positionMs.takeIf { it > 0 && !video.facts.completed } ?: 0L
            val frame = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val r = android.media.MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, video.uri)
                        r.getFrameAtTime(at * 1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally { r.release() }
                }.getOrNull()
            }
            moments.create(
                com.parallax.player.data.db.MomentEntity(
                    videoId = video.id,
                    videoUri = video.uri.toString(),
                    videoTitle = video.title,
                    startMs = at,
                    title = context.getString(R.string.moment_default_title, com.parallax.core.format.Formatters.duration(at)),
                    color = 0xFF5E5CE6.toInt(),
                    createdAtMs = System.currentTimeMillis(),
                ),
                frame,
            )
            events.send(AppEvent.Message(context.getString(R.string.msg_moment_added, video.title)))
        }
    }

    /** After the system moved a file to the trash: rescan so it leaves the library. */
    fun onTrashed() {
        viewModelScope.launch {
            library.scan()
            events.send(AppEvent.Message(context.getString(R.string.msg_trashed)))
        }
    }
}
