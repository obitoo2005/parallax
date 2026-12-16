package com.parallax.player.ui.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.queue.QuantumQueue
import com.parallax.core.queue.QueuePlan
import com.parallax.core.queue.QueueRules
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QueuePreview(val plan: QueuePlan, val videos: List<LibraryVideo>, val folders: List<String>, val librarySize: Int)

@HiltViewModel
class QuantumQueueViewModel @Inject constructor(
    library: LibraryRepository,
    private val controller: PlayerController,
) : ViewModel() {
    val rules = MutableStateFlow(QueueRules(seed = System.nanoTime()))

    val preview: StateFlow<QueuePreview?> = combine(library.videos, rules) { videos, r ->
        val byId = videos.associateBy { it.id }
        val plan = QuantumQueue.build(videos.map { it.facts }, r, System.currentTimeMillis())
        QueuePreview(
            plan = plan,
            videos = plan.videos.mapNotNull { byId[it.id] },
            folders = videos.mapNotNull { it.facts.folder }.distinct().sortedBy { it.lowercase() },
            librarySize = videos.size,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(block: (QueueRules) -> QueueRules) = rules.update(block)
    fun reshuffle() = rules.update { it.copy(seed = System.nanoTime()) }
    fun exclude(id: Long) = rules.update { it.copy(excludedIds = it.excludedIds + id, pinnedIds = it.pinnedIds - id) }
    fun pin(id: Long) = rules.update { it.copy(pinnedIds = (it.pinnedIds - id) + id) }
    fun clearOverrides() = rules.update { it.copy(excludedIds = emptySet(), pinnedIds = emptyList()) }
    fun reset() { rules.value = QueueRules(seed = System.nanoTime()) }

    fun play(videos: List<LibraryVideo>, from: Int = 0) = viewModelScope.launch {
        if (videos.isNotEmpty()) controller.playVideos(videos, from)
    }
}
