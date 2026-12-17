package com.parallax.player.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Transaction
    @Query("SELECT * FROM videos")
    fun observeAll(): Flow<List<VideoWithState>>

    @Transaction
    @Query("SELECT * FROM videos WHERE id = :id")
    fun observe(id: Long): Flow<VideoWithState?>

    @Transaction
    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun get(id: Long): VideoWithState?

    @Query("SELECT * FROM videos WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): VideoEntity?

    @Query("SELECT COUNT(*) FROM videos")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM videos")
    suspend fun allVideos(): List<VideoEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(videos: List<VideoEntity>)

    /** Refresh MediaStore-owned columns of an existing row without wiping probe results. */
    @Query(
        """UPDATE videos SET uri = :uri, volume = :volume, displayName = :displayName, title = :title,
        bucketId = :bucketId, bucketName = :bucketName, relativePath = :relativePath, mimeType = :mimeType,
        durationMs = COALESCE(:durationMs, durationMs), sizeBytes = :sizeBytes, width = COALESCE(:width, width),
        height = COALESCE(:height, height), rotation = COALESCE(:rotation, rotation), dateAddedMs = :dateAddedMs,
        dateModifiedMs = :dateModifiedMs, dateTakenMs = :dateTakenMs, lastSeenScanId = :scanId,
        probedAtMs = CASE WHEN dateModifiedMs IS NOT :dateModifiedMs OR sizeBytes IS NOT :sizeBytes THEN NULL ELSE probedAtMs END
        WHERE id = :id"""
    )
    suspend fun refresh(
        id: Long, uri: String, volume: String, displayName: String, title: String?, bucketId: Long?,
        bucketName: String?, relativePath: String?, mimeType: String?, durationMs: Long?, sizeBytes: Long?,
        width: Int?, height: Int?, rotation: Int?, dateAddedMs: Long, dateModifiedMs: Long?, dateTakenMs: Long?,
        scanId: Long,
    )

    @Query("DELETE FROM videos WHERE lastSeenScanId != :scanId")
    suspend fun deleteNotSeenIn(scanId: Long): Int

    @Query("SELECT * FROM videos WHERE probedAtMs IS NULL ORDER BY dateAddedMs DESC LIMIT :limit")
    suspend fun unprobed(limit: Int): List<VideoEntity>

    @Query("SELECT COUNT(*) FROM videos WHERE probedAtMs IS NULL")
    fun observeUnprobedCount(): Flow<Int>

    @Query(
        """UPDATE videos SET probedAtMs = :probedAt, probeFailed = :failed, probeError = :error,
        durationMs = COALESCE(:durationMs, durationMs), width = COALESCE(:width, width), height = COALESCE(:height, height),
        rotation = COALESCE(:rotation, rotation), frameRate = :frameRate, bitrate = :bitrate, videoMime = :videoMime,
        audioMime = :audioMime, audioChannels = :audioChannels, audioSampleRate = :audioSampleRate,
        audioTrackCount = :audioTrackCount, subtitleTrackCount = :subtitleTrackCount, hasAudio = :hasAudio,
        colorTransfer = :colorTransfer, colorStandard = :colorStandard, isHdr = :isHdr,
        latitude = :latitude, longitude = :longitude WHERE id = :id"""
    )
    suspend fun saveProbe(
        id: Long, probedAt: Long, failed: Boolean, error: String?, durationMs: Long?, width: Int?, height: Int?,
        rotation: Int?, frameRate: Float?, bitrate: Int?, videoMime: String?, audioMime: String?,
        audioChannels: Int?, audioSampleRate: Int?, audioTrackCount: Int?, subtitleTrackCount: Int?,
        hasAudio: Boolean?, colorTransfer: Int?, colorStandard: Int?, isHdr: Boolean?,
        latitude: Double?, longitude: Double?,
    )
}

data class RememberedSubtitle(val videoId: Long, val subtitleUri: String)

@Dao
interface VideoStateDao {
    @Query("SELECT videoId, subtitleUri FROM video_state WHERE videoId IN (:videoIds) AND subtitleUri IS NOT NULL")
    suspend fun rememberedSubtitles(videoIds: List<Long>): List<RememberedSubtitle>

    @Query("SELECT * FROM video_state WHERE videoId = :videoId")
    suspend fun get(videoId: Long): VideoStateEntity?

    @Query("SELECT * FROM video_state WHERE videoId = :videoId")
    fun observe(videoId: Long): Flow<VideoStateEntity?>

    @Upsert
    suspend fun upsert(state: VideoStateEntity)

    @Query("UPDATE video_state SET watchedRanges = NULL, replayHeat = NULL, positionMs = 0, completed = 0, watchCount = 0, lastWatchedMs = NULL, totalWatchMs = 0")
    suspend fun clearAllHistory()

    @Query("UPDATE video_state SET watchedRanges = NULL, replayHeat = NULL WHERE videoId = :videoId")
    suspend fun clearGhost(videoId: Long)
}

@Dao
interface MomentDao {
    @Query("SELECT * FROM moments ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<MomentEntity>>

    @Query("SELECT * FROM moments WHERE videoId = :videoId ORDER BY startMs")
    fun observeForVideo(videoId: Long): Flow<List<MomentEntity>>

    @Query("SELECT * FROM moments WHERE id = :id")
    suspend fun get(id: Long): MomentEntity?

    @Insert
    suspend fun insert(moment: MomentEntity): Long

    @Upsert
    suspend fun upsert(moment: MomentEntity)

    @Delete
    suspend fun delete(moment: MomentEntity)
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: PlaybackSessionEntity)

    @Query("SELECT * FROM playback_sessions WHERE startedAtMs >= :sinceMs ORDER BY startedAtMs DESC")
    fun observeSince(sinceMs: Long): Flow<List<PlaybackSessionEntity>>

    @Query("SELECT COALESCE(SUM(watchedMs), 0) FROM playback_sessions")
    fun observeTotalWatchMs(): Flow<Long>

    @Query("DELETE FROM playback_sessions")
    suspend fun clear()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observePlaylist(id: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylist(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position")
    fun observeEntries(playlistId: Long): Flow<List<PlaylistEntryEntity>>

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position")
    suspend fun entries(playlistId: Long): List<PlaylistEntryEntity>

    @Query("SELECT COUNT(*) FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun count(playlistId: Long): Int

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Insert
    suspend fun insertEntries(entries: List<PlaylistEntryEntity>)

    @Query("DELETE FROM playlist_entries WHERE id = :entryId")
    suspend fun deleteEntry(entryId: Long)

    @Query("UPDATE playlist_entries SET position = :position WHERE id = :entryId")
    suspend fun setPosition(entryId: Long, position: Int)

    @Transaction
    suspend fun reorder(entryIdsInOrder: List<Long>) {
        entryIdsInOrder.forEachIndexed { i, id -> setPosition(id, i) }
    }
}
