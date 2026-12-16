package com.parallax.player.ui.moments

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.MomentsRepository
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface MomentsUiState {
    data object Loading : MomentsUiState
    data object Empty : MomentsUiState
    data class Ready(val moments: List<MomentEntity>, val query: String, val total: Int) : MomentsUiState
}

@HiltViewModel
class MomentsViewModel @Inject constructor(
    private val repository: MomentsRepository,
    private val library: LibraryRepository,
    private val controller: PlayerController,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val state: StateFlow<MomentsUiState> = combine(repository.moments, query) { all, q ->
        if (all.isEmpty()) return@combine MomentsUiState.Empty
        val needle = q.trim().lowercase()
        val filtered = if (needle.isEmpty()) all else all.filter { m ->
            listOf(m.title, m.note, m.tags, m.videoTitle, m.subtitleExcerpt.orEmpty()).any { it.lowercase().contains(needle) }
        }
        MomentsUiState.Ready(filtered, q, all.size)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MomentsUiState.Loading)

    fun setQuery(q: String) { query.value = q }

    /** Opens the video at the moment, at the speed it was captured with. */
    fun play(moment: MomentEntity, onStarted: () -> Unit) {
        viewModelScope.launch {
            // Prefer the library's current URI and title; fall back to what was stored.
            val video = library.get(moment.videoId)
            val uri: Uri = video?.uri ?: moment.videoUri.toUri()
            controller.play(listOf(QueueEntry(uri, video?.title ?: moment.videoTitle, moment.videoId, startMs = moment.startMs)))
            if (moment.playbackSpeed != 1f) controller.setSpeed(moment.playbackSpeed)
            onStarted()
        }
    }

    fun update(moment: MomentEntity) { viewModelScope.launch { repository.update(moment) } }
    fun delete(moment: MomentEntity) { viewModelScope.launch { repository.delete(moment) } }
}
