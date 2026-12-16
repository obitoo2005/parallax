package com.parallax.player.analysis

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.core.net.toUri
import com.parallax.core.analysis.AnalysisCodec
import com.parallax.core.analysis.EchoMatch
import com.parallax.core.analysis.EchoMoments
import com.parallax.core.analysis.Genome
import com.parallax.core.analysis.GenomeBuilder
import com.parallax.core.analysis.HashedFrame
import com.parallax.core.analysis.Teleport
import com.parallax.core.analysis.TeleportHit
import com.parallax.core.analysis.TeleportQuery
import com.parallax.core.analysis.VideoAnalysis
import com.parallax.core.subtitle.SubtitleCue
import com.parallax.core.subtitle.SubtitleParser
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.VideoAnalysisEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AnalysisState {
    data object None : AnalysisState
    data class Queued(val position: Int) : AnalysisState
    data class Running(val progress: Float) : AnalysisState
    data class Ready(val analysis: VideoAnalysis, val genome: Genome?, val analyzedAtMs: Long, val stale: Boolean) : AnalysisState
    data class Failed(val message: String) : AnalysisState
}

/** Runs video analysis one video at a time, stores results, and answers the signature features' questions. */
@Singleton
class AnalysisRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: ParallaxDatabase,
    private val library: LibraryRepository,
    private val analyzer: VideoAnalyzer,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val dao = db.analysisDao()
    private val cache = LruCache<Long, VideoAnalysis>(8)
    private val queue = Channel<Long>(Channel.UNLIMITED)
    private val pending = MutableStateFlow<List<Long>>(emptyList())
    private val running = MutableStateFlow<Pair<Long, Float>?>(null)
    private val runMutex = Mutex()
    private var worker: Job? = null

    val analyzedIds: Flow<List<Long>> = dao.observeAnalyzedIds()
    val activity: StateFlow<Pair<Long, Float>?> = running.asStateFlow()
    val pendingIds: StateFlow<List<Long>> = pending.asStateFlow()

    fun observe(video: LibraryVideo): Flow<AnalysisState> =
        combine(dao.observe(video.id), running, pending) { row, run, queued ->
            when {
                run?.first == video.id -> AnalysisState.Running(run.second)
                video.id in queued -> AnalysisState.Queued(queued.indexOf(video.id) + 1)
                row == null -> AnalysisState.None
                row.failed -> AnalysisState.Failed(row.error ?: "")
                else -> {
                    val a = decode(row) ?: return@combine AnalysisState.Failed("")
                    AnalysisState.Ready(
                        analysis = a,
                        genome = GenomeBuilder.build(a),
                        analyzedAtMs = row.analyzedAtMs,
                        stale = row.sourceModifiedMs != null && video.entity.dateModifiedMs != null &&
                            video.entity.dateModifiedMs > row.sourceModifiedMs,
                    )
                }
            }
        }

    /** Adds [videoId] to the analysis queue. Analyses run one at a time in the app's scope. */
    fun request(videoId: Long) {
        if (videoId in pending.value || running.value?.first == videoId) return
        pending.update { it + videoId }
        queue.trySend(videoId)
        if (worker?.isActive != true) worker = scope.launch { drain() }
    }

    fun cancel(videoId: Long) = pending.update { it - videoId }

    private suspend fun drain() {
        for (id in queue) {
            if (id !in pending.value) continue
            pending.update { it - id }
            analyzeNow(id)
            if (pending.value.isEmpty()) break
        }
    }

    /** Analyses one video now. Used by the queue and by the background worker. */
    suspend fun analyzeNow(videoId: Long): Boolean = runMutex.withLock {
        val video = library.get(videoId) ?: return@withLock false
        running.value = videoId to 0f
        try {
            val result = withContext(Dispatchers.Default) {
                analyzer.analyze(video.uri, video.facts.durationMs) { p -> running.value = videoId to p }
            }
            val genome = GenomeBuilder.build(result.analysis)
            dao.upsert(
                VideoAnalysisEntity(
                    videoId = videoId,
                    analyzedAtMs = System.currentTimeMillis(),
                    sourceModifiedMs = video.entity.dateModifiedMs,
                    sampleIntervalMs = result.intervalMs,
                    data = AnalysisCodec.encode(result.analysis),
                    genome = genome?.let { GenomeBuilder.encodeDescriptor(it.descriptor) },
                ),
            )
            cache.put(videoId, result.analysis)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            dao.upsert(
                VideoAnalysisEntity(
                    videoId = videoId, analyzedAtMs = System.currentTimeMillis(), sourceModifiedMs = video.entity.dateModifiedMs,
                    sampleIntervalMs = 0, data = null, genome = null, failed = true, error = e.message ?: e.javaClass.simpleName,
                ),
            )
            false
        } finally {
            running.value = null
        }
    }

    suspend fun delete(videoId: Long) {
        cache.remove(videoId)
        dao.delete(videoId)
    }

    suspend fun analysis(videoId: Long): VideoAnalysis? {
        cache.get(videoId)?.let { return it }
        val row = dao.get(videoId) ?: return null
        return decode(row)
    }

    private fun decode(row: VideoAnalysisEntity): VideoAnalysis? {
        cache.get(row.videoId)?.let { return it }
        val bytes = row.data ?: return null
        return AnalysisCodec.decode(bytes)?.also { cache.put(row.videoId, it) }
    }

    /** Videos whose Genome descriptor is closest to [videoId]'s, best first. Estimates, not facts. */
    suspend fun similar(videoId: Long, limit: Int = 8, minimum: Float = 0.80f): List<Pair<Long, Float>> = withContext(Dispatchers.Default) {
        val rows = dao.genomes()
        val mine = rows.firstOrNull { it.videoId == videoId }?.let { GenomeBuilder.decodeDescriptor(it.genome) } ?: return@withContext emptyList()
        rows.asSequence().filter { it.videoId != videoId }
            .mapNotNull { r -> GenomeBuilder.decodeDescriptor(r.genome)?.let { r.videoId to GenomeBuilder.similarity(mine, it) } }
            .filter { it.second >= minimum }
            .sortedByDescending { it.second }
            .take(limit).toList()
    }

    /** Echo Moments: frames in other analysed videos that look like frames in [videoId]. */
    suspend fun echoes(videoId: Long): List<EchoMatch> = withContext(Dispatchers.Default) {
        val mine = analysis(videoId)?.frames?.map { HashedFrame(videoId, it.timeMs, it.hash, it.luma) } ?: return@withContext emptyList()
        val others = ArrayList<HashedFrame>()
        for (id in dao.analyzedIds()) {
            if (id == videoId) continue
            val row = dao.get(id) ?: continue
            val bytes = row.data ?: continue
            AnalysisCodec.decode(bytes)?.frames?.forEach { others += HashedFrame(id, it.timeMs, it.hash, it.luma) }
        }
        EchoMoments.find(mine, others)
    }

    /**
     * Video Teleport across the library. Picture and sound queries search analysed videos; word queries
     * search the subtitle files Parallax has for each video.
     */
    suspend fun teleport(query: TeleportQuery, videos: List<LibraryVideo>): List<TeleportHit> = withContext(Dispatchers.Default) {
        val hits = ArrayList<TeleportHit>()
        when (query) {
            is TeleportQuery.Words -> for (v in videos) {
                val cues = cuesFor(v) ?: continue
                hits += Teleport.search(v.id, null, cues, query)
            }
            is TeleportQuery.Unsupported -> Unit
            else -> {
                val ids = dao.analyzedIds().toSet()
                for (v in videos) {
                    if (v.id !in ids) continue
                    hits += Teleport.search(v.id, analysis(v.id), null, query)
                }
            }
        }
        hits.sortedByDescending { it.score }
    }

    /** Parsed cues from the external subtitle file linked to [video], if any and readable. */
    suspend fun cuesFor(video: LibraryVideo): List<SubtitleCue>? = withContext(Dispatchers.IO) {
        val uri: Uri = video.state?.subtitleUri?.toUri() ?: return@withContext null
        runCatching {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return@runCatching null
            SubtitleParser.parse(text, SubtitleParser.detect(name, text))
        }.getOrNull()
    }
}
