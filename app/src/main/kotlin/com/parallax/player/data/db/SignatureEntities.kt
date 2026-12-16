package com.parallax.player.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Parallax's own measurements of one video (frames and audio loudness), see core AnalysisCodec.
 * Kept apart from [VideoEntity] so rescans never discard it.
 */
@Entity(tableName = "video_analysis")
data class VideoAnalysisEntity(
    @PrimaryKey val videoId: Long,
    val analyzedAtMs: Long,
    /** The file's modification time when analysed; a newer file means the analysis is stale. */
    val sourceModifiedMs: Long?,
    val sampleIntervalMs: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val data: ByteArray?,
    /** Video Genome descriptor, comma-separated, for similarity without decoding [data]. */
    val genome: String?,
    val failed: Boolean = false,
    val error: String? = null,
) {
    override fun equals(other: Any?): Boolean = other is VideoAnalysisEntity && other.videoId == videoId && other.analyzedAtMs == analyzedAtMs && other.failed == failed
    override fun hashCode(): Int = (videoId * 31 + analyzedAtMs).hashCode()
}

/** Scene Deck edits: non-destructive order, tags and hidden scenes, keyed by the scene's start. */
@Entity(tableName = "scene_edits", primaryKeys = ["videoId", "sceneStartMs"], indices = [Index("videoId")])
data class SceneEditEntity(
    val videoId: Long,
    val sceneStartMs: Long,
    val sceneEndMs: Long,
    val position: Int,
    val tag: String = "",
    /** Hidden scenes are skipped during playback of this video. */
    val hidden: Boolean = false,
)

/** A Playback DNA rule, see core PlaybackDna. */
@Entity(tableName = "dna_rules")
data class DnaRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** folder, orientation, longer_than, shorter_than or name_contains. */
    val matchType: String,
    val matchValue: String,
    val enabled: Boolean = true,
    val speed: Float? = null,
    val subtitlesOn: Boolean? = null,
    val skipSilence: Boolean? = null,
    val portraitLock: Boolean? = null,
    val position: Int = 0,
    val createdAtMs: Long,
)

/** A Playback Time Machine checkpoint: the queue and its context at one moment. */
@Entity(tableName = "checkpoints", indices = [Index("createdAtMs")])
data class CheckpointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMs: Long,
    /** True for checkpoints the user saved by hand; automatic ones are pruned. */
    val manual: Boolean,
    val label: String,
    /** JSON of the queue entries, see TimeMachine.Snapshot. */
    val queueJson: String,
    val index: Int,
    val positionMs: Long,
    val speed: Float,
    val repeatMode: Int,
    val shuffle: Boolean,
)

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM video_analysis WHERE videoId = :videoId")
    fun observe(videoId: Long): Flow<VideoAnalysisEntity?>

    @Query("SELECT * FROM video_analysis WHERE videoId = :videoId")
    suspend fun get(videoId: Long): VideoAnalysisEntity?

    @Query("SELECT videoId FROM video_analysis WHERE failed = 0")
    fun observeAnalyzedIds(): Flow<List<Long>>

    @Query("SELECT videoId FROM video_analysis WHERE failed = 0")
    suspend fun analyzedIds(): List<Long>

    @Query("SELECT videoId, genome FROM video_analysis WHERE failed = 0 AND genome IS NOT NULL")
    suspend fun genomes(): List<GenomeRow>

    @Upsert
    suspend fun upsert(row: VideoAnalysisEntity)

    @Query("DELETE FROM video_analysis WHERE videoId = :videoId")
    suspend fun delete(videoId: Long)

    @Query("DELETE FROM video_analysis WHERE videoId NOT IN (SELECT id FROM videos)")
    suspend fun deleteOrphans()
}

data class GenomeRow(val videoId: Long, val genome: String?)

@Dao
interface SceneEditDao {
    @Query("SELECT * FROM scene_edits WHERE videoId = :videoId ORDER BY position")
    fun observe(videoId: Long): Flow<List<SceneEditEntity>>

    @Query("SELECT * FROM scene_edits WHERE videoId = :videoId AND hidden = 1")
    suspend fun hidden(videoId: Long): List<SceneEditEntity>

    @Upsert
    suspend fun upsertAll(rows: List<SceneEditEntity>)

    @Query("DELETE FROM scene_edits WHERE videoId = :videoId")
    suspend fun clear(videoId: Long)
}

@Dao
interface DnaRuleDao {
    @Query("SELECT * FROM dna_rules ORDER BY position, id")
    fun observeAll(): Flow<List<DnaRuleEntity>>

    @Query("SELECT * FROM dna_rules ORDER BY position, id")
    suspend fun all(): List<DnaRuleEntity>

    @Upsert
    suspend fun upsert(rule: DnaRuleEntity)

    @Query("DELETE FROM dna_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CheckpointDao {
    @Query("SELECT * FROM checkpoints ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<CheckpointEntity>>

    @Query("SELECT * FROM checkpoints WHERE id = :id")
    suspend fun get(id: Long): CheckpointEntity?

    @Upsert
    suspend fun upsert(row: CheckpointEntity): Long

    @Query("DELETE FROM checkpoints WHERE id = :id")
    suspend fun delete(id: Long)

    /** Keeps the newest [keep] automatic checkpoints. */
    @Query("DELETE FROM checkpoints WHERE manual = 0 AND id NOT IN (SELECT id FROM checkpoints WHERE manual = 0 ORDER BY createdAtMs DESC LIMIT :keep)")
    suspend fun pruneAutomatic(keep: Int)

    @Query("DELETE FROM checkpoints")
    suspend fun clear()
}
