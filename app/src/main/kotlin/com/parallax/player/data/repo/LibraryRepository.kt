package com.parallax.player.data.repo

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.parallax.core.model.VideoFacts
import com.parallax.core.timeline.WatchRanges
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.VideoEntity
import com.parallax.player.data.db.VideoStateEntity
import com.parallax.player.data.db.VideoWithState
import com.parallax.player.data.media.MediaAccess
import com.parallax.player.data.media.MediaPermissions
import com.parallax.player.data.media.MediaStoreScanner
import com.parallax.player.data.media.MetadataProbe
import com.parallax.player.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A library video: the platform-free facts plus what Android needs to open it. */
data class LibraryVideo(
    val facts: VideoFacts,
    val uri: Uri,
    val entity: VideoEntity,
    val state: VideoStateEntity?,
) {
    val id: Long get() = facts.id
    val title: String get() = facts.title
}

sealed interface ScanState {
    data object Idle : ScanState
    data object Scanning : ScanState
    data class Done(val found: Int, val removed: Int, val atMs: Long) : ScanState
    data class Failed(val message: String) : ScanState
}

@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: ParallaxDatabase,
    private val scanner: MediaStoreScanner,
    private val probe: MetadataProbe,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val videoDao = db.videoDao()
    private val stateDao = db.videoStateDao()
    private val scanMutex = Mutex()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _access = MutableStateFlow(MediaPermissions.current(context))
    val access: StateFlow<MediaAccess> = _access.asStateFlow()

    /**
     * Every indexed video, read once and shared by all screens. Built off the main thread, since
     * the table is read again whenever any video's state changes (for example every few seconds
     * of watch history while something plays).
     */
    private val all: Flow<List<LibraryVideo>> = videoDao.observeAll()
        .map { rows -> rows.map { it.toLibraryVideo() } }
        .flowOn(Dispatchers.Default)
        .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** Every visible video. Hidden videos are kept out of the library but not deleted. */
    val videos: Flow<List<LibraryVideo>> = all
        .map { list -> list.filter { it.state?.hidden != true } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    val hiddenVideos: Flow<List<LibraryVideo>> = all
        .map { list -> list.filter { it.state?.hidden == true } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    val unprobedCount: Flow<Int> = videoDao.observeUnprobedCount()

    fun observe(id: Long): Flow<LibraryVideo?> = videoDao.observe(id).map { it?.toLibraryVideo() }

    suspend fun get(id: Long): LibraryVideo? = videoDao.get(id)?.toLibraryVideo()

    suspend fun findByUri(uri: Uri): LibraryVideo? =
        videoDao.findByUri(uri.toString())?.let { videoDao.get(it.id)?.toLibraryVideo() }

    fun refreshAccess(): MediaAccess = MediaPermissions.current(context).also { _access.value = it }

    /**
     * Brings the index in line with MediaStore. When access was revoked the index is cleared,
     * so no thumbnails or metadata of files the app can no longer see stay on screen.
     */
    suspend fun scan(): ScanState = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            _scanState.value = ScanState.Scanning
            val access = refreshAccess()
            try {
                val scanId = System.currentTimeMillis()
                val found = if (access == MediaAccess.NONE) emptyList() else scanner.scan()
                var removed = 0
                db.withTransaction {
                    videoDao.insertNew(found.map { s ->
                        VideoEntity(
                            id = s.id, uri = s.uri.toString(), volume = s.volume, displayName = s.displayName,
                            title = s.title, bucketId = s.bucketId, bucketName = s.bucketName, relativePath = s.relativePath,
                            mimeType = s.mimeType, durationMs = s.durationMs, sizeBytes = s.sizeBytes, width = s.width,
                            height = s.height, rotation = s.rotation, dateAddedMs = s.dateAddedMs,
                            dateModifiedMs = s.dateModifiedMs, dateTakenMs = s.dateTakenMs, lastSeenScanId = scanId,
                        )
                    })
                    for (s in found) {
                        videoDao.refresh(
                            id = s.id, uri = s.uri.toString(), volume = s.volume, displayName = s.displayName,
                            title = s.title, bucketId = s.bucketId, bucketName = s.bucketName, relativePath = s.relativePath,
                            mimeType = s.mimeType, durationMs = s.durationMs, sizeBytes = s.sizeBytes, width = s.width,
                            height = s.height, rotation = s.rotation, dateAddedMs = s.dateAddedMs,
                            dateModifiedMs = s.dateModifiedMs, dateTakenMs = s.dateTakenMs, scanId = scanId,
                        )
                    }
                    removed = videoDao.deleteNotSeenIn(scanId)
                }
                ScanState.Done(found.size, removed, System.currentTimeMillis())
            } catch (e: Exception) {
                Log.e(TAG, "Scan failed", e)
                ScanState.Failed(e.message ?: e.javaClass.simpleName)
            }.also { _scanState.value = it }
        }
    }

    /** Reads technical metadata for up to [limit] videos that haven't been probed. Returns how many were processed. */
    suspend fun probePending(limit: Int): Int = withContext(Dispatchers.IO) {
        val batch = videoDao.unprobed(limit)
        for (v in batch) {
            val now = System.currentTimeMillis()
            try {
                val r = probe.probe(v.uri.toUri())
                videoDao.saveProbe(
                    id = v.id, probedAt = now, failed = false, error = null, durationMs = r.durationMs,
                    width = r.width, height = r.height, rotation = r.rotation, frameRate = r.frameRate,
                    bitrate = r.bitrate, videoMime = r.videoMime, audioMime = r.audioMime,
                    audioChannels = r.audioChannels, audioSampleRate = r.audioSampleRate,
                    audioTrackCount = r.audioTrackCount, subtitleTrackCount = r.subtitleTrackCount,
                    hasAudio = r.hasAudio, colorTransfer = r.colorTransfer, colorStandard = r.colorStandard,
                    isHdr = r.isHdr, latitude = r.latitude, longitude = r.longitude,
                )
            } catch (e: Exception) {
                videoDao.saveProbe(
                    id = v.id, probedAt = now, failed = true, error = (e.message ?: e.javaClass.simpleName).take(200),
                    durationMs = null, width = null, height = null, rotation = null, frameRate = null, bitrate = null,
                    videoMime = null, audioMime = null, audioChannels = null, audioSampleRate = null,
                    audioTrackCount = null, subtitleTrackCount = null, hasAudio = null, colorTransfer = null,
                    colorStandard = null, isHdr = null, latitude = null, longitude = null,
                )
            }
        }
        batch.size
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = updateState(id) { it.copy(favorite = favorite) }
    suspend fun setHidden(id: Long, hidden: Boolean) = updateState(id) { it.copy(hidden = hidden) }
    suspend fun setCustomTitle(id: Long, title: String?) = updateState(id) { it.copy(customTitle = title?.takeIf { t -> t.isNotBlank() }) }
    suspend fun setPreferredSpeed(id: Long, speed: Float?) = updateState(id) { it.copy(preferredSpeed = speed) }
    suspend fun setSubtitleUri(id: Long, uri: String?) = updateState(id) { it.copy(subtitleUri = uri) }
    suspend fun clearGhost(id: Long) = stateDao.clearGhost(id)

    suspend fun updateState(id: Long, transform: (VideoStateEntity) -> VideoStateEntity) {
        db.withTransaction {
            val current = stateDao.get(id) ?: VideoStateEntity(videoId = id)
            stateDao.upsert(transform(current))
        }
    }

    private var observerJob: Job? = null
    private var observer: ContentObserver? = null

    /** Rescan (debounced) whenever MediaStore reports a change while the app process is alive. */
    fun startObservingMediaStore() {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                observerJob?.cancel()
                observerJob = appScope.launch {
                    delay(1500)
                    scan()
                }
            }
        }
        context.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, o)
        observer = o
    }

    private fun VideoWithState.toLibraryVideo(): LibraryVideo {
        val v = video
        val s = state
        val duration = v.durationMs
        val ranges = WatchRanges.decode(s?.watchedRanges)
        val facts = VideoFacts(
            id = v.id,
            title = s?.customTitle ?: v.displayName.substringBeforeLast('.').ifBlank { v.displayName },
            folder = v.bucketName,
            mimeType = v.mimeType,
            durationMs = duration,
            sizeBytes = v.sizeBytes,
            width = v.width,
            height = v.height,
            rotationDegrees = v.rotation,
            frameRate = v.frameRate,
            videoCodec = v.videoMime,
            audioCodec = v.audioMime,
            hasAudio = v.hasAudio,
            isHdr = v.isHdr,
            subtitleTrackCount = v.subtitleTrackCount,
            dateAddedMs = v.dateAddedMs,
            dateModifiedMs = v.dateModifiedMs,
            dateTakenMs = v.dateTakenMs,
            bitrate = v.bitrate,
            probeFailed = v.probeFailed,
            positionMs = s?.positionMs ?: 0,
            watchCount = s?.watchCount ?: 0,
            lastWatchedMs = s?.lastWatchedMs,
            completed = s?.completed ?: false,
            favorite = s?.favorite ?: false,
            watchedFraction = if (duration != null && duration > 0) WatchRanges.coverage(ranges, duration) else 0f,
        )
        return LibraryVideo(facts, v.uri.toUri(), v, s)
    }

    private companion object { const val TAG = "LibraryRepository" }
}
