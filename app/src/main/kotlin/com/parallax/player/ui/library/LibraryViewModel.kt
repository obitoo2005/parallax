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

data class FolderSummary(val name: String, val count: Int, val cover: LibraryVideo)

sealed interface LibraryUiState {
    data object Loading : LibraryUiState
    data object NoAccess : LibraryUiState
    data class Ready(
        val videos: List<LibraryVideo>,
        val folders: List<FolderSummary>,
        val total: Int,
        val totalBytes: Long,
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

    init {
        viewModelScope.launch {
            val s = settingsRepository.settings.first()
            query.compareAndSet(null, LibraryQuery(sort = SortOrder(s.librarySort, s.librarySortDescending)))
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
        library.videos, library.access, library.scanState, query, combine(description, settingsRepository.settings) { d, s -> d to s },
    ) { videos, access, scan, q, (desc, settings) ->
        if (q == null) return@combine LibraryUiState.Loading
        if (access == MediaAccess.NONE && videos.isEmpty()) return@combine LibraryUiState.NoAccess
        val byId = videos.associateBy { it.id }
        val now = System.currentTimeMillis()
        val result = LibraryQueryEngine.apply(videos.map { it.facts }, q, now).mapNotNull { byId[it.id] }
        val folders = result.groupBy { it.facts.folder ?: "" }
            .map { (name, list) -> FolderSummary(name, list.size, list.maxBy { it.facts.dateAddedMs }) }
            .sortedBy { it.name.lowercase() }
        LibraryUiState.Ready(
            videos = result,
            folders = folders,
            total = videos.size,
            totalBytes = videos.sumOf { it.facts.sizeBytes ?: 0L },
            query = q,
            description = desc,
            active = QuickFilter.entries.filter { it.isOn(q.filter) }.toSet(),
            layout = settings.libraryLayout,
            scanning = scan is ScanState.Scanning,
            partial = access == MediaAccess.PARTIAL,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    fun setText(text: String) = editFilter { it.copy(text = text) }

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
