package com.parallax.player.ui.playlists

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.R
import com.parallax.player.data.db.PlaylistEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.PlaylistItem
import com.parallax.player.data.repo.PlaylistRepository
import com.parallax.player.data.repo.PlaylistSummary
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import com.parallax.player.studio.StudioEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The list of playlists, and adding videos or ranges to one from anywhere in the app. */
@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val repo: PlaylistRepository,
    private val library: LibraryRepository,
    private val smartStore: com.parallax.player.data.settings.SmartPlaylistStore,
) : ViewModel() {
    /** Null while loading. */
    val playlists: StateFlow<List<PlaylistSummary>?> =
        repo.observePlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saved smart playlists with how many videos match each now. Null while loading. */
    val smart: StateFlow<List<SmartSummary>?> =
        kotlinx.coroutines.flow.combine(smartStore.playlists, library.videos) { list, videos ->
            val facts = videos.map { it.facts }
            val now = System.currentTimeMillis()
            list.map { sp -> SmartSummary(sp, com.parallax.core.library.SmartPlaylists.evaluate(facts, sp, now).size) }
        }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saves a suggested smart playlist under [name] (its name in the user's language). */
    fun addSuggestion(sp: com.parallax.core.library.SmartPlaylist, name: String, then: (String) -> Unit) = viewModelScope.launch {
        smartStore.save(sp.copy(name = name))
        then(sp.id)
    }

    fun create(name: String, then: (Long) -> Unit = {}) = viewModelScope.launch {
        if (name.isNotBlank()) then(repo.create(name))
    }

    fun rename(p: PlaylistEntity, name: String) = viewModelScope.launch { if (name.isNotBlank()) repo.rename(p, name) }
    fun delete(p: PlaylistEntity) = viewModelScope.launch { repo.delete(p) }

    /**
     * Adds [videoId] to a playlist, or to a new one named [newName]: the whole video when [ranges]
     * is null, otherwise each range in order as its own segment.
     */
    fun add(videoId: Long, playlistId: Long?, newName: String?, ranges: List<Pair<Long, Long>>?, done: (Boolean) -> Unit) = viewModelScope.launch {
        val video = library.get(videoId)
        if (video == null) { done(false); return@launch }
        val id = playlistId ?: newName?.takeIf { it.isNotBlank() }?.let { repo.create(it) } ?: run { done(false); return@launch }
        if (ranges == null) repo.add(id, video) else ranges.forEach { (a, b) -> repo.add(id, video, a, b) }
        done(true)
    }
}

data class SmartSummary(val playlist: com.parallax.core.library.SmartPlaylist, val count: Int)

data class ExportState(val progress: Int? = null, val message: String? = null)

/** One playlist: its entries, playback and export as a single video. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: PlaylistRepository,
    private val controller: PlayerController,
    private val studio: StudioEngine,
) : ViewModel() {
    private val id = MutableStateFlow<Long?>(null)

    val playlist: StateFlow<PlaylistEntity?> = id.filterNotNull().flatMapLatest { repo.observePlaylist(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while loading. */
    val items: StateFlow<List<PlaylistItem>?> = id.filterNotNull().flatMapLatest { repo.observeItems(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _export = MutableStateFlow(ExportState())
    val export: StateFlow<ExportState> = _export.asStateFlow()
    private var exportJob: Job? = null

    fun open(playlistId: Long) { id.value = playlistId }

    fun move(item: PlaylistItem, delta: Int) = viewModelScope.launch { repo.move(item.entry.playlistId, item.entry.id, delta) }
    fun remove(item: PlaylistItem) = viewModelScope.launch { repo.remove(item.entry.playlistId, item.entry.id) }

    /** Plays the entries that still exist, starting at [index]. Ranges stop at their end and move on. */
    fun play(index: Int, onStarted: () -> Unit) = viewModelScope.launch {
        val list = items.value ?: return@launch
        val name = playlist.value?.name
        val playable = list.withIndex().filter { it.value.video != null }
        if (playable.isEmpty()) return@launch
        val start = playable.indexOfFirst { it.index >= index }.coerceAtLeast(0)
        controller.play(
            playable.map { (_, item) ->
                val v: LibraryVideo = item.video!!
                QueueEntry(
                    v.uri, v.title, v.id,
                    startMs = item.entry.clipStartMs,
                    endMs = item.entry.clipEndMs,
                    clipLabel = if (item.isClip) name else null,
                )
            },
            start,
        )
        onStarted()
    }

    /** Joins every available entry into one new video file. Originals are untouched. */
    fun exportVideo() {
        if (exportJob?.isActive == true) return
        val list = items.value?.filter { it.video != null }.orEmpty()
        if (list.isEmpty()) return
        val first = list.first().video!!.facts
        exportJob = viewModelScope.launch {
            _export.value = ExportState(progress = 0)
            _export.value = try {
                val out = studio.joinSegments(
                    segments = list.map { StudioEngine.Segment(it.video!!.uri, it.entry.clipStartMs, it.entry.clipEndMs) },
                    baseName = playlist.value?.name ?: "playlist",
                    width = first.displayWidth ?: 1280,
                    height = first.displayHeight ?: 720,
                    anyHdr = list.any { it.video!!.facts.isHdr == true },
                    onProgress = { p -> _export.value = ExportState(progress = p) },
                )
                ExportState(message = context.getString(R.string.playlist_exported, "${out.relativePath}/${out.displayName}"))
            } catch (e: kotlinx.coroutines.CancellationException) {
                ExportState(message = context.getString(R.string.playlist_export_cancelled))
            } catch (e: Exception) {
                ExportState(message = context.getString(R.string.playlist_export_failed, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    fun cancelExport() { exportJob?.cancel() }
    fun clearExportMessage() { _export.value = ExportState() }
}
