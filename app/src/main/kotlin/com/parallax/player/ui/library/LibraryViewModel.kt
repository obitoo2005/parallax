package com.parallax.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.model.Orientation
import com.parallax.core.model.WatchState
import com.parallax.core.query.LibraryFilter
import com.parallax.core.query.LibraryQuery
import com.parallax.core.query.LibraryQueryEngine
import com.parallax.core.query.LongRange
import com.parallax.core.query.SortField
import com.parallax.core.query.SortOrder
import com.parallax.player.data.media.MediaAccess
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.ScanState
import com.parallax.player.data.settings.LibraryLayout
import com.parallax.player.data.settings.SettingsRepository
import com.parallax.player.ui.navigation.UiRequests
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One-tap filters shown as chips. Each maps onto a real [LibraryFilter] field. */
enum class QuickFilter { UNWATCHED, IN_PROGRESS, FAVORITES, LANDSCAPE, PORTRAIT, UHD, HDR, SHORT, LONG, PROBLEMS }

/** What a folder holds, read from where it sits, so it can be named the way a phone's gallery names it. */
enum class FolderKind { CAMERA, SCREEN_RECORDINGS, DOWNLOADS, WHATSAPP, WHATSAPP_BUSINESS, TELEGRAM, TIKTOK, INSTAGRAM, SNAPCHAT, MOVIES, OTHER }

/**
 * One folder of videos on the phone. [key] is the system's own id for the folder, so two folders
 * that share a name (WhatsApp's and WhatsApp Business's "Sent") stay apart. [sent] marks such a
 * "Sent" folder inside an app's own folder.
 */
data class FolderSummary(
    val key: String,
    val name: String,
    val kind: FolderKind,
    val sent: Boolean,
    val count: Int,
    val cover: LibraryVideo,
    val latestMs: Long,
)

internal fun LibraryVideo.folderKey(): String =
    entity.bucketId?.toString() ?: entity.relativePath ?: facts.folder.orEmpty()

internal fun folderKind(bucket: String, path: String): FolderKind {
    val b = bucket.trim().lowercase()
    val all = (path.lowercase() + "/" + b)
    val squashed = all.replace(" ", "").replace("_", "").replace("-", "")
    return when {
        "com.whatsapp.w4b" in all || "whatsapp business" in all || "whatsappbusiness" in squashed -> FolderKind.WHATSAPP_BUSINESS
        "whatsapp" in all -> FolderKind.WHATSAPP
        "telegram" in all -> FolderKind.TELEGRAM
        "tiktok" in all || "com.zhiliaoapp" in all || "musically" in all -> FolderKind.TIKTOK
        "instagram" in all -> FolderKind.INSTAGRAM
        "snapchat" in all -> FolderKind.SNAPCHAT
        "screenrecord" in squashed || "screencapture" in squashed -> FolderKind.SCREEN_RECORDINGS
        b == "camera" || path.lowercase().startsWith("dcim/camera") -> FolderKind.CAMERA
        b == "download" || b == "downloads" || path.lowercase().startsWith("download") -> FolderKind.DOWNLOADS
        b == "movies" -> FolderKind.MOVIES
        else -> FolderKind.OTHER
    }
}

internal fun groupFolders(videos: List<LibraryVideo>): List<FolderSummary> =
    videos.groupBy { it.folderKey() }.map { (key, list) ->
        val first = list.first()
        val bucket = first.entity.bucketName ?: first.facts.folder.orEmpty()
        val path = first.entity.relativePath.orEmpty().trimEnd('/')
        val kind = folderKind(bucket, path)
        val name = bucket.ifBlank { path.substringAfterLast('/') }
        val cover = list.maxBy { it.facts.dateAddedMs }
        FolderSummary(
            key = key, name = name, kind = kind,
            sent = kind != FolderKind.OTHER && bucket.trim().equals("sent", ignoreCase = true),
            count = list.size, cover = cover, latestMs = cover.facts.dateAddedMs,
        )
    }.sortedWith(compareBy<FolderSummary> { it.kind != FolderKind.CAMERA }.thenByDescending { it.latestMs })

sealed interface LibraryUiState {
    data object Loading : LibraryUiState
    data object NoAccess : LibraryUiState
    data class Ready(
        /** What the screen shows: every match, or one folder's videos when a folder is open. */
        val videos: List<LibraryVideo>,
        /** Every video that matches the filters, for the header's count. */
        val matched: List<LibraryVideo>,
        val folders: List<FolderSummary>,
        /** "By folders" is on: the library shows folders, as a phone's gallery does. */
        val byFolders: Boolean,
        val openFolder: FolderSummary?,
        val total: Int,
        val query: LibraryQuery,
        val description: String?,
        val active: Set<QuickFilter>,
        val layout: LibraryLayout,
        val scanning: Boolean,
        val partial: Boolean,
    ) : LibraryUiState
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val requests: UiRequests,
) : ViewModel() {

    private val query = MutableStateFlow<LibraryQuery?>(null)
    private val description = MutableStateFlow<String?>(null)
    private val byFolders = MutableStateFlow(false)
    private val openFolderKey = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val s = settingsRepository.settings.first()
            query.compareAndSet(null, LibraryQuery(sort = SortOrder(s.librarySort, s.librarySortDescending)))
            // The old folders layout is now the "By folders" pill.
            if (s.libraryLayout == LibraryLayout.FOLDERS) {
                byFolders.value = true
                settingsRepository.update { it.copy(libraryLayout = LibraryLayout.GRID) }
            }
        }
        viewModelScope.launch {
            requests.libraryQuery.collect { req ->
                if (req != null) {
                    query.value = req.first
                    description.value = req.second
                    requests.consumeLibraryQuery()
                }
            }
        }
    }

    val state: StateFlow<LibraryUiState> = combine(
        library.videos, library.access, library.scanState, query,
        combine(description, settingsRepository.settings, byFolders, openFolderKey) { d, s, f, o -> Extras(d, s, f, o) },
    ) { videos, access, scan, q, (desc, settings, folderMode, openKey) ->
        if (q == null) return@combine LibraryUiState.Loading
        if (access == MediaAccess.NONE && videos.isEmpty()) return@combine LibraryUiState.NoAccess
        val byId = videos.associateBy { it.id }
        val now = System.currentTimeMillis()
        val result = LibraryQueryEngine.apply(videos.map { it.facts }, q, now).mapNotNull { byId[it.id] }
        val folders = if (folderMode) groupFolders(result) else emptyList()
        val open = if (folderMode && openKey != null) folders.firstOrNull { it.key == openKey } else null
        LibraryUiState.Ready(
            videos = if (open != null) result.filter { it.folderKey() == open.key } else result,
            matched = result,
            folders = folders,
            byFolders = folderMode,
            openFolder = open,
            total = videos.size,
            query = q,
            description = desc,
            active = QuickFilter.entries.filter { it.isOn(q.filter) }.toSet(),
            layout = settings.libraryLayout,
            scanning = scan is ScanState.Scanning,
            partial = access == MediaAccess.PARTIAL,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    fun setText(text: String) = editFilter { it.copy(text = text) }

    /** Turns "By folders" on or off. Turning it off also closes any open folder. */
    fun setByFolders(on: Boolean) {
        byFolders.value = on
        if (!on) openFolderKey.value = null
    }

    fun openFolder(key: String?) { openFolderKey.value = key }

    fun showAll() {
        clearFilters()
        setByFolders(false)
    }

    fun toggle(filter: QuickFilter) = editFilter { f ->
        val on = filter.isOn(f)
        when (filter) {
            QuickFilter.UNWATCHED -> f.copy(watchStates = f.watchStates.toggle(WatchState.UNWATCHED, on))
            QuickFilter.IN_PROGRESS -> f.copy(watchStates = f.watchStates.toggle(WatchState.IN_PROGRESS, on))
            QuickFilter.FAVORITES -> f.copy(favoritesOnly = !on)
            QuickFilter.LANDSCAPE -> f.copy(orientations = f.orientations.toggle(Orientation.LANDSCAPE, on))
            QuickFilter.PORTRAIT -> f.copy(orientations = f.orientations.toggle(Orientation.PORTRAIT, on))
            QuickFilter.UHD -> f.copy(minHeightPixels = if (on) null else 2160)
            QuickFilter.HDR -> f.copy(hdr = if (on) null else true)
            QuickFilter.SHORT -> f.copy(durationMs = if (on) LongRange() else LongRange(max = 3 * 60_000L))
            QuickFilter.LONG -> f.copy(durationMs = if (on) LongRange() else LongRange(min = 20 * 60_000L))
            QuickFilter.PROBLEMS -> f.copy(problemFilesOnly = !on)
        }
    }

    fun setFolder(folder: String?) = editFilter { it.copy(folders = folder?.let { f -> setOf(f) } ?: emptySet()) }

    fun clearFilters() {
        description.value = null
        query.update { it?.copy(filter = LibraryFilter()) }
    }

    fun setSort(field: SortField) {
        val current = query.value?.sort
        val descending = if (current?.field == field) !current.descending else field.defaultDescending()
        query.update { it?.copy(sort = SortOrder(field, descending)) }
        viewModelScope.launch { settingsRepository.update { it.copy(librarySort = field, librarySortDescending = descending) } }
    }

    fun setLayout(layout: LibraryLayout) {
        viewModelScope.launch { settingsRepository.update { it.copy(libraryLayout = layout) } }
    }

    fun setFavorite(video: LibraryVideo, favorite: Boolean) {
        viewModelScope.launch { library.setFavorite(video.id, favorite) }
    }

    private fun editFilter(transform: (LibraryFilter) -> LibraryFilter) {
        description.value = null
        query.update { it?.copy(filter = transform(it.filter)) }
    }

    private fun <T> Set<T>.toggle(value: T, on: Boolean) = if (on) this - value else this + value

    private fun QuickFilter.isOn(f: LibraryFilter): Boolean = when (this) {
        QuickFilter.UNWATCHED -> WatchState.UNWATCHED in f.watchStates
        QuickFilter.IN_PROGRESS -> WatchState.IN_PROGRESS in f.watchStates
        QuickFilter.FAVORITES -> f.favoritesOnly
        QuickFilter.LANDSCAPE -> Orientation.LANDSCAPE in f.orientations
        QuickFilter.PORTRAIT -> Orientation.PORTRAIT in f.orientations
        QuickFilter.UHD -> f.minHeightPixels == 2160
        QuickFilter.HDR -> f.hdr == true
        QuickFilter.SHORT -> f.durationMs == LongRange(max = 3 * 60_000L)
        QuickFilter.LONG -> f.durationMs == LongRange(min = 20 * 60_000L)
        QuickFilter.PROBLEMS -> f.problemFilesOnly
    }

    private fun SortField.defaultDescending() = this != SortField.TITLE && this != SortField.FOLDER
}

private data class Extras(
    val description: String?,
    val settings: com.parallax.player.data.settings.AppSettings,
    val byFolders: Boolean,
    val openKey: String?,
)
