package com.parallax.player.ui.teleport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.analysis.TeleportHit
import com.parallax.core.analysis.TeleportParser
import com.parallax.core.analysis.TeleportQuery
import com.parallax.player.analysis.AnalysisRepository
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface TeleportResult {
    data object Idle : TeleportResult
    data object Searching : TeleportResult
    data class Unsupported(val text: String) : TeleportResult
    data class Done(val query: TeleportQuery, val hits: List<Pair<TeleportHit, LibraryVideo>>) : TeleportResult
}

data class Coverage(val analyzed: Int, val withSubtitles: Int, val total: Int)

@HiltViewModel
class TeleportViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val analysis: AnalysisRepository,
    private val controller: PlayerController,
) : ViewModel() {
    val result = MutableStateFlow<TeleportResult>(TeleportResult.Idle)
    private var job: Job? = null

    val coverage: StateFlow<Coverage> = combine(library.videos, analysis.analyzedIds) { videos, ids ->
        val set = ids.toSet()
        Coverage(videos.count { it.id in set }, videos.count { it.state?.subtitleUri != null }, videos.size)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Coverage(0, 0, 0))

    fun search(text: String) {
        val query = TeleportParser.parse(text) ?: return
        job?.cancel()
        if (query is TeleportQuery.Unsupported) {
            result.value = TeleportResult.Unsupported(query.text)
            return
        }
        result.value = TeleportResult.Searching
        job = viewModelScope.launch {
            val videos = library.videos.first()
            val byId = videos.associateBy { it.id }
            val hits = analysis.teleport(query, videos).mapNotNull { h -> byId[h.videoId]?.let { h to it } }.take(MAX)
            result.value = TeleportResult.Done(query, hits)
        }
    }

    fun play(hit: TeleportHit, video: LibraryVideo) = viewModelScope.launch {
        controller.playVideos(listOf(video), 0, hit.startMs)
    }

    private companion object { const val MAX = 200 }
}
