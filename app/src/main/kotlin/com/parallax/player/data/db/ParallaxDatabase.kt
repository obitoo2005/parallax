package com.parallax.player.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        VideoEntity::class,
        VideoStateEntity::class,
        MomentEntity::class,
        PlaybackSessionEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ParallaxDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun videoStateDao(): VideoStateDao
    abstract fun momentDao(): MomentDao
    abstract fun sessionDao(): SessionDao
    abstract fun playlistDao(): PlaylistDao
}
