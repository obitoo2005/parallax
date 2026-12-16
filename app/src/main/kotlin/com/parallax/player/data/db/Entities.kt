package com.parallax.player.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * One video that MediaStore reported as accessible. MediaStore stays authoritative: rows are
 * removed when a rescan no longer sees the file. Nullable technical fields mean "unknown".
 */
@Entity(
    tableName = "videos",
    indices = [Index("bucketId"), Index("dateAddedMs"), Index("volume")],
)
data class VideoEntity(
    @PrimaryKey val id: Long,
    val uri: String,
    val volume: String,
    val displayName: String,
    val title: String?,
    val bucketId: Long?,
    val bucketName: String?,
    val relativePath: String?,
    val mimeType: String?,
    val durationMs: Long?,
    val sizeBytes: Long?,
    val width: Int?,
    val height: Int?,
    val rotation: Int?,
    val dateAddedMs: Long,
    val dateModifiedMs: Long?,
    val dateTakenMs: Long?,
    val lastSeenScanId: Long,
    // Filled in by the metadata probe.
    val probedAtMs: Long? = null,
    val probeFailed: Boolean = false,
    val probeError: String? = null,
    val frameRate: Float? = null,
    val bitrate: Int? = null,
    val videoMime: String? = null,
    val audioMime: String? = null,
    val audioChannels: Int? = null,
    val audioSampleRate: Int? = null,
    val audioTrackCount: Int? = null,
    val subtitleTrackCount: Int? = null,
    val hasAudio: Boolean? = null,
    val colorTransfer: Int? = null,
    val colorStandard: Int? = null,
    val isHdr: Boolean? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** The user's own relationship with a video. Kept apart from [VideoEntity] so rescans never touch it. */
@Entity(tableName = "video_state")
data class VideoStateEntity(
    @PrimaryKey val videoId: Long,
    val positionMs: Long = 0,
    val watchCount: Int = 0,
    val lastWatchedMs: Long? = null,
    val completed: Boolean = false,
    val favorite: Boolean = false,
    /** Ghost Timeline: merged watched ranges, see WatchRanges.encode. */
    val watchedRanges: String? = null,
    /** Replay heat buckets, see ReplayHeat.encode. */
    val replayHeat: String? = null,
    val totalWatchMs: Long = 0,
    /** Playback DNA: per-video speed, or null to use the default. */
    val preferredSpeed: Float? = null,
    val subtitleUri: String? = null,
    val audioDelayMs: Long? = null,
    val customTitle: String? = null,
    val hidden: Boolean = false,
)

data class VideoWithState(
    @Embedded val video: VideoEntity,
    @Relation(parentColumn = "id", entityColumn = "videoId")
    val state: VideoStateEntity?,
)

/** A Moment Capsule: a saved point or range with its playback context. */
@Entity(
    tableName = "moments",
    indices = [Index("videoId"), Index("createdAtMs")],
)
data class MomentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: Long,
    val videoUri: String,
    val videoTitle: String,
    val startMs: Long,
    val endMs: Long? = null,
    val title: String,
    val note: String = "",
    val tags: String = "",
    val color: Int,
    val screenshotPath: String? = null,
    val subtitleExcerpt: String? = null,
    val playbackSpeed: Float = 1f,
    val createdAtMs: Long,
)

/** One continuous stretch of viewing, for analytics and the Time Machine. */
@Entity(
    tableName = "playback_sessions",
    indices = [Index("videoId"), Index("startedAtMs")],
)
data class PlaybackSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: Long,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedMs: Long,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val speed: Float,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val color: Int? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "playlist_entries",
    foreignKeys = [ForeignKey(
        entity = PlaylistEntity::class,
        parentColumns = ["id"],
        childColumns = ["playlistId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("playlistId"), Index("videoId")],
)
data class PlaylistEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val videoId: Long,
    /** Fallback reference when the MediaStore id changes (e.g. after a move): used for missing-file recovery. */
    val displayName: String,
    val position: Int,
    /** Temporal playlist support: a clip of the video instead of the whole thing. */
    @ColumnInfo(defaultValue = "NULL") val clipStartMs: Long? = null,
    @ColumnInfo(defaultValue = "NULL") val clipEndMs: Long? = null,
)
