package com.parallax.player.ui.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import com.parallax.player.analysis.AnalysisState
import com.parallax.player.analysis.AnalysisRepository
import com.parallax.core.analysis.Genome
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.MomentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DetailsUiState {
    data object Loading : DetailsUiState
    data object Missing : DetailsUiState
    data class Ready(val video: LibraryVideo, val moments: List<MomentEntity>, val genome: Genome? = null) : DetailsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val library: LibraryRepository,
    moments: MomentsRepository,
    analysis: AnalysisRepository,
) : ViewModel() {
    private val id = MutableStateFlow<Long?>(null)

    val state: StateFlow<DetailsUiState> = id.filterNotNull().flatMapLatest { videoId ->
        library.observe(videoId).flatMapLatest { v ->
            if (v == null) flowOf(DetailsUiState.Missing)
            else combine(moments.forVideo(videoId), analysis.observe(v)) { m, a ->
                DetailsUiState.Ready(v, m, (a as? AnalysisState.Ready)?.genome)
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailsUiState.Loading)

    fun load(videoId: Long) { id.value = videoId }

    fun setFavorite(favorite: Boolean) = withId { library.setFavorite(it, favorite) }
    fun setHidden(hidden: Boolean) = withId { library.setHidden(it, hidden) }
    fun rename(title: String?) = withId { library.setCustomTitle(it, title) }
    fun clearGhost() = withId { library.clearGhost(it) }
    fun clearPreferredSpeed() = withId { library.setPreferredSpeed(it, null) }

    private fun withId(block: suspend (Long) -> Unit) {
        val v = id.value ?: return
        viewModelScope.launch { block(v) }
    }
}
