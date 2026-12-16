package com.parallax.player.data.repo

import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.PlaylistEntity
import com.parallax.player.data.db.PlaylistEntryEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import javax.inject.Inject
import javax.inject.Singleton

/** A playlist with how many entries it holds. */
data class PlaylistSummary(val playlist: PlaylistEntity, val count: Int)

/**
 * One entry: a whole video, or a time range of it (a temporal playlist segment). [video] is null
 * when the file is no longer in the library; [entry] still keeps its name.
 */
data class PlaylistItem(val entry: PlaylistEntryEntity, val video: LibraryVideo?) {
    val isClip get() = entry.clipStartMs != null || entry.clipEndMs != null
    val startMs get() = entry.clipStartMs ?: 0L
    /** End of the range, or the video's end for a whole video. Null when unknown. */
    val endMs get() = entry.clipEndMs ?: video?.facts?.durationMs
    val lengthMs get() = endMs?.let { (it - startMs).coerceAtLeast(0) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PlaylistRepository @Inject constructor(
    db: ParallaxDatabase,
    private val library: LibraryRepository,
) {
    private val dao = db.playlistDao()

    fun observePlaylists(): Flow<List<PlaylistSummary>> =
        dao.observePlaylists().mapLatest { list -> list.map { PlaylistSummary(it, dao.count(it.id)) } }

    fun observePlaylist(id: Long): Flow<PlaylistEntity?> = dao.observePlaylist(id)

    fun observeItems(id: Long): Flow<List<PlaylistItem>> =
        dao.observeEntries(id).mapLatest { entries -> entries.map { PlaylistItem(it, library.get(it.videoId)) } }

    suspend fun create(name: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertPlaylist(PlaylistEntity(name = name.trim().take(MAX_NAME), createdAtMs = now, updatedAtMs = now))
    }

    suspend fun rename(p: PlaylistEntity, name: String) =
        dao.upsertPlaylist(p.copy(name = name.trim().take(MAX_NAME), updatedAtMs = System.currentTimeMillis()))

    suspend fun delete(p: PlaylistEntity) = dao.deletePlaylist(p)

    /** Adds a whole video, or the range [startMs, endMs) of it, at the end of the playlist. */
    suspend fun add(playlistId: Long, video: LibraryVideo, startMs: Long? = null, endMs: Long? = null) {
        val clip = startMs != null && endMs != null && endMs > startMs
        dao.insertEntries(
            listOf(
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    videoId = video.id,
                    displayName = video.title,
                    position = dao.count(playlistId),
                    clipStartMs = if (clip) startMs else null,
                    clipEndMs = if (clip) endMs else null,
                ),
            ),
        )
        touch(playlistId)
    }

    suspend fun remove(playlistId: Long, entryId: Long) {
        dao.deleteEntry(entryId)
        dao.reorder(dao.entries(playlistId).map { it.id })
        touch(playlistId)
    }

    /** Moves an entry one place up (-1) or down (+1). */
    suspend fun move(playlistId: Long, entryId: Long, delta: Int) {
        val ids = dao.entries(playlistId).map { it.id }.toMutableList()
        val i = ids.indexOf(entryId)
        val j = i + delta
        if (i < 0 || j !in ids.indices) return
        ids[i] = ids[j].also { ids[j] = ids[i] }
        dao.reorder(ids)
        touch(playlistId)
    }

    private suspend fun touch(id: Long) {
        dao.getPlaylist(id)?.let { dao.upsertPlaylist(it.copy(updatedAtMs = System.currentTimeMillis())) }
    }

    companion object { const val MAX_NAME = 60 }
}
