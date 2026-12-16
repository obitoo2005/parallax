package com.parallax.player.data.repo

import android.content.Context
import android.graphics.Bitmap
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.db.ParallaxDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Moment Capsules. Screenshots live in app-private storage and are deleted with their moment. */
@Singleton
class MomentsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    db: ParallaxDatabase,
) {
    private val dao = db.momentDao()
    private val dir: File get() = File(context.filesDir, "moments").apply { mkdirs() }

    val moments: Flow<List<MomentEntity>> = dao.observeAll()
    fun forVideo(videoId: Long): Flow<List<MomentEntity>> = dao.observeForVideo(videoId)
    suspend fun get(id: Long): MomentEntity? = dao.get(id)

    suspend fun create(moment: MomentEntity, screenshot: Bitmap?): Long = withContext(Dispatchers.IO) {
        val id = dao.insert(moment)
        if (screenshot != null) {
            val file = File(dir, "moment_$id.jpg")
            runCatching {
                file.outputStream().use { screenshot.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                dao.upsert(moment.copy(id = id, screenshotPath = file.absolutePath))
            }
        }
        id
    }

    suspend fun update(moment: MomentEntity) = dao.upsert(moment)

    suspend fun delete(moment: MomentEntity) = withContext(Dispatchers.IO) {
        dao.delete(moment)
        moment.screenshotPath?.let { path ->
            val f = File(path)
            // Only ever delete files inside our own moments directory.
            if (f.canonicalPath.startsWith(dir.canonicalPath)) f.delete()
        }
    }
}
