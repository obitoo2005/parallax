package com.parallax.player.data.db

import androidx.room.AutoMigration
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
        VideoAnalysisEntity::class,
        SceneEditEntity::class,
        DnaRuleEntity::class,
        CheckpointEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ParallaxDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun videoStateDao(): VideoStateDao
    abstract fun momentDao(): MomentDao
    abstract fun sessionDao(): SessionDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun analysisDao(): AnalysisDao
    abstract fun sceneEditDao(): SceneEditDao
    abstract fun dnaRuleDao(): DnaRuleDao
    abstract fun checkpointDao(): CheckpointDao
}
