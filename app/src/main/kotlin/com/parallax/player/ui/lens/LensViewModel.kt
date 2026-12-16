package com.parallax.player.ui.lens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.analysis.Analysis
import com.parallax.core.analysis.EchoMatch
import com.parallax.core.analysis.LevelPoint
import com.parallax.core.analysis.Scene
import com.parallax.core.analysis.TimeSpan
import com.parallax.player.analysis.AnalysisRepository
import com.parallax.player.analysis.AnalysisState
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.SceneEditEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.MomentsRepository
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the Temporal Lens draws, computed once per analysis. */
data class LensLayers(
    val durationMs: Long,
    val motion: List<LevelPoint>,
    val brightness: List<LevelPoint>,
    val audio: List<LevelPoint>,
    val silences: List<TimeSpan>,
    val scenes: List<Scene>,
)

/** A scene card in the Scene Deck: the measured scene plus the user's edits. */
data class DeckScene(val scene: Scene, val position: Int, val tag: String, val hidden: Boolean)

sealed interface LensUiState {
    data object Loading : LensUiState
    data object Missing : LensUiState
    data class Ready(
        val video: LibraryVideo,
        val analysis: AnalysisState,
        val layers: LensLayers?,
        val deck: List<DeckScene>,
        val moments: List<MomentEntity>,
    ) : LensUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LensViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val analysis: AnalysisRepository,
    private val controller: PlayerController,
    db: ParallaxDatabase,
    moments: MomentsRepository,
) : ViewModel() {
    private val edits = db.sceneEditDao()
    private val id = MutableStateFlow<Long?>(null)

    val echoes = MutableStateFlow<List<Pair<EchoMatch, LibraryVideo?>>?>(null)
    val similar = MutableStateFlow<List<Pair<LibraryVideo, Float>>?>(null)

    val state: StateFlow<LensUiState> = id.filterNotNull().flatMapLatest { videoId ->
        library.observe(videoId).flatMapLatest { v ->
            if (v == null) flowOf(LensUiState.Missing)
            else combine(
                analysis.observe(v).map { it to layersOf(it) },
                edits.observe(videoId),
                moments.forVideo(videoId),
            ) { (a, layers), e, m ->
                LensUiState.Ready(v, a, layers, deckOf(layers?.scenes.orEmpty(), e), m)
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LensUiState.Loading)

    fun load(videoId: Long) {
        if (id.value == videoId) return
        id.value = videoId
        echoes.value = null
        similar.value = null
    }

    fun analyze() = id.value?.let { analysis.request(it) }
    fun cancel() = id.value?.let { analysis.cancel(it) }

    fun findEchoes() {
        val v = id.value ?: return
        viewModelScope.launch {
            echoes.value = analysis.echoes(v).map { it to library.get(it.otherVideoId) }
        }
    }

    fun findSimilar() {
        val v = id.value ?: return
        viewModelScope.launch {
            similar.value = analysis.similar(v).mapNotNull { (otherId, score) -> library.get(otherId)?.let { it to score } }
        }
    }

    fun playFrom(video: LibraryVideo, ms: Long) = viewModelScope.launch {
        controller.playVideos(listOf(video), 0, ms)
    }

    /** Plays the visible scenes of the deck in deck order, each as a clip. */
    fun playDeck(video: LibraryVideo, deck: List<DeckScene>, fromIndex: Int = 0) = viewModelScope.launch {
        val clips = deck.filter { !it.hidden }
        if (clips.isEmpty()) return@launch
        val entries = clips.map {
            QueueEntry(video.uri, video.title, video.id, startMs = it.scene.startMs, endMs = it.scene.endMs, clipLabel = it.tag.ifBlank { null })
        }
        val start = clips.indexOfFirst { it == deck.getOrNull(fromIndex) }.coerceAtLeast(0)
        controller.play(entries, start)
    }

    fun setTag(deck: List<DeckScene>, scene: DeckScene, tag: String) = save(deck.map { if (it == scene) it.copy(tag = tag.trim()) else it })
    fun toggleHidden(deck: List<DeckScene>, scene: DeckScene) = save(deck.map { if (it == scene) it.copy(hidden = !it.hidden) else it })

    fun move(deck: List<DeckScene>, from: Int, to: Int) {
        if (from !in deck.indices || to !in deck.indices) return
        val list = deck.toMutableList()
        list.add(to, list.removeAt(from))
        save(list)
    }

    fun resetDeck() {
        val v = id.value ?: return
        viewModelScope.launch { edits.clear(v) }
    }

    private fun save(deck: List<DeckScene>) {
        val v = id.value ?: return
        viewModelScope.launch {
            edits.upsertAll(
                deck.mapIndexed { i, d ->
                    SceneEditEntity(videoId = v, sceneStartMs = d.scene.startMs, sceneEndMs = d.scene.endMs, position = i, tag = d.tag, hidden = d.hidden)
                },
            )
        }
    }

    private fun layersOf(state: AnalysisState): LensLayers? {
        val a = (state as? AnalysisState.Ready)?.analysis ?: return null
        return LensLayers(
            durationMs = a.durationMs,
            motion = Analysis.motion(a.frames),
            brightness = Analysis.brightness(a.frames),
            audio = Analysis.audioActivity(a),
            silences = Analysis.silences(a),
            scenes = Analysis.scenes(a),
        )
    }

    private fun deckOf(scenes: List<Scene>, edits: List<SceneEditEntity>): List<DeckScene> {
        val byStart = edits.associateBy { it.sceneStartMs }
        return scenes.mapIndexed { i, s ->
            val e = byStart[s.startMs]
            DeckScene(s, e?.position ?: (EDITLESS + i), e?.tag.orEmpty(), e?.hidden ?: false)
        }.sortedWith(compareBy({ it.position }, { it.scene.startMs }))
    }

    private companion object {
        /** Scenes without a saved edit keep their natural order after edited ones. */
        const val EDITLESS = 100_000
    }
}
