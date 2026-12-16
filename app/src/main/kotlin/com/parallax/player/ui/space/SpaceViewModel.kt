package com.parallax.player.ui.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.parallax.player.capability.CapabilityReport
import com.parallax.player.capability.DeviceCapabilities
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.PlaybackSessionEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.ScanState
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SpaceStats(
    val videoCount: Int = 0,
    val totalBytes: Long = 0,
    val totalDurationMs: Long = 0,
    val watchedMs: Long = 0,
    val momentCount: Int = 0,
    val unprobed: Int = 0,
)

@HiltViewModel
class SpaceViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val db: ParallaxDatabase,
    private val capabilities: DeviceCapabilities,
) : ViewModel() {

    val settings: StateFlow<AppSettings?> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val scanState: StateFlow<ScanState> = library.scanState
    val hidden: StateFlow<List<LibraryVideo>> = library.hiddenVideos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<SpaceStats> = combine(
        library.videos, db.sessionDao().observeTotalWatchMs(), db.momentDao().observeAll(), library.unprobedCount,
    ) { videos, watched, moments, unprobed ->
        SpaceStats(
            videoCount = videos.size,
            totalBytes = videos.sumOf { it.facts.sizeBytes ?: 0L },
            totalDurationMs = videos.sumOf { it.facts.durationMs ?: 0L },
            watchedMs = watched,
            momentCount = moments.size,
            unprobed = unprobed,
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpaceStats())

    val sessions: StateFlow<List<PlaybackSessionEntity>> = db.sessionDao().observeSince(0)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _report = MutableStateFlow<CapabilityReport?>(null)
    val report: StateFlow<CapabilityReport?> = _report.asStateFlow()

    fun loadCapabilities() {
        if (_report.value != null) return
        viewModelScope.launch { _report.value = withContext(Dispatchers.Default) { capabilities.report } }
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun unhide(video: LibraryVideo) { viewModelScope.launch { library.setHidden(video.id, false) } }

    /** Clears resume points, Ghost Timeline, replay heat and sessions. Favorites, titles and Moments stay. */
    fun clearHistory() {
        viewModelScope.launch {
            db.withTransaction {
                db.videoStateDao().clearAllHistory()
                db.sessionDao().clear()
            }
        }
    }
}
