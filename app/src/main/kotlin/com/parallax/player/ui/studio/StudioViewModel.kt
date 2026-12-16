package com.parallax.player.ui.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.core.command.StudioToolName
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.studio.StudioEngine
import com.parallax.player.studio.StudioOutput
import com.parallax.player.ui.navigation.UiRequests
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StudioTool { TRIM, EXTRACT_AUDIO, CONTACT_SHEET }

sealed interface JobState {
    data object Idle : JobState
    data class Running(val tool: StudioTool, val progress: Int) : JobState
    data class Done(val tool: StudioTool, val output: StudioOutput) : JobState
    data class Failed(val tool: StudioTool, val message: String) : JobState
}

data class StudioUiState(
    val tool: StudioTool? = null,
    val video: LibraryVideo? = null,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val columns: Int = 4,
    val rows: Int = 5,
    val job: JobState = JobState.Idle,
)

@HiltViewModel
class StudioViewModel @Inject constructor(
    private val engine: StudioEngine,
    private val library: LibraryRepository,
    private val requests: UiRequests,
) : ViewModel() {

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()
    val videos: StateFlow<List<LibraryVideo>> = library.videos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var job: Job? = null

    init {
        viewModelScope.launch {
            requests.studioTool.collect { req ->
                if (req != null) {
                    requests.consumeStudioTool()
                    val tool = when (req.first) {
                        StudioToolName.TRIM -> StudioTool.TRIM
                        StudioToolName.EXTRACT_AUDIO -> StudioTool.EXTRACT_AUDIO
                        StudioToolName.CONTACT_SHEET -> StudioTool.CONTACT_SHEET
                    }
                    openTool(tool)
                    req.second?.let { id -> library.get(id)?.let(::selectVideo) }
                }
            }
        }
    }

    fun openTool(tool: StudioTool?) {
        if (_state.value.job is JobState.Running) return
        _state.update { StudioUiState(tool = tool, video = if (tool == null) null else it.video, startMs = it.startMs, endMs = it.endMs) }
    }

    fun selectVideo(video: LibraryVideo) {
        val d = video.facts.durationMs ?: 0
        _state.update { it.copy(video = video, startMs = 0, endMs = d, job = JobState.Idle) }
    }

    fun clearVideo() = _state.update { it.copy(video = null, job = JobState.Idle) }

    fun setRange(start: Long, end: Long) = _state.update { it.copy(startMs = start, endMs = end) }
    fun setGrid(columns: Int, rows: Int) = _state.update { it.copy(columns = columns, rows = rows) }

    fun run() {
        val s = _state.value
        val tool = s.tool ?: return
        val v = s.video ?: return
        if (s.job is JobState.Running) return
        _state.update { it.copy(job = JobState.Running(tool, 0)) }
        job = viewModelScope.launch {
            val progress: (Int) -> Unit = { p -> _state.update { st -> st.copy(job = JobState.Running(tool, p)) } }
            val result = runCatching {
                when (tool) {
                    StudioTool.TRIM -> engine.trim(v.uri, v.title, s.startMs, s.endMs, progress)
                    StudioTool.EXTRACT_AUDIO -> {
                        val whole = s.startMs == 0L && s.endMs == (v.facts.durationMs ?: 0)
                        engine.extractAudio(v.uri, v.title, if (whole) null else s.startMs, if (whole) null else s.endMs, progress)
                    }
                    StudioTool.CONTACT_SHEET -> engine.contactSheet(v.uri, v.title, s.columns, s.rows, progress)
                }
            }
            _state.update { st ->
                st.copy(
                    job = result.fold(
                        onSuccess = { JobState.Done(tool, it) },
                        onFailure = { e ->
                            if (e is kotlinx.coroutines.CancellationException) JobState.Idle
                            else JobState.Failed(tool, e.message ?: e.javaClass.simpleName)
                        },
                    ),
                )
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(job = JobState.Idle) }
    }
}
