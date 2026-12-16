package com.parallax.player.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.discover.DiscoverEngine
import com.parallax.core.discover.SectionKind
import com.parallax.player.data.media.MediaAccess
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.ScanState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DiscoverRow(val kind: SectionKind, val videos: List<LibraryVideo>)

sealed interface DiscoverUiState {
    data object Loading : DiscoverUiState
    data object NoAccess : DiscoverUiState
    data class Empty(val scanning: Boolean, val partial: Boolean) : DiscoverUiState
    data class Ready(val rows: List<DiscoverRow>, val hero: LibraryVideo?, val total: Int, val partial: Boolean) : DiscoverUiState
    data class Failed(val message: String) : DiscoverUiState
}

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    library: LibraryRepository,
) : ViewModel() {

    val state: StateFlow<DiscoverUiState> = combine(library.videos, library.access, library.scanState) { videos, access, scan ->
        when {
            access == MediaAccess.NONE && videos.isEmpty() -> DiscoverUiState.NoAccess
            videos.isEmpty() && scan is ScanState.Failed -> DiscoverUiState.Failed(scan.message)
            videos.isEmpty() -> DiscoverUiState.Empty(scanning = scan is ScanState.Scanning || scan is ScanState.Idle, partial = access == MediaAccess.PARTIAL)
            else -> {
                val byId = videos.associateBy { it.id }
                val sections = DiscoverEngine.sections(videos.map { it.facts }, System.currentTimeMillis())
                val rows = sections.map { s -> DiscoverRow(s.kind, s.videos.mapNotNull { byId[it.id] }) }
                // The hero is the thing you were last watching, else the newest video: always real.
                val hero = rows.firstOrNull { it.kind == SectionKind.CONTINUE }?.videos?.firstOrNull()
                    ?: videos.maxByOrNull { it.facts.dateAddedMs }
                DiscoverUiState.Ready(rows, hero, videos.size, access == MediaAccess.PARTIAL)
            }
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState.Loading)
}
