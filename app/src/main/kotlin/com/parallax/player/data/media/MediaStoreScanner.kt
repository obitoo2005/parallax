package com.parallax.player.data.media

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** A row as MediaStore reports it, before it is merged into the index. */
data class ScannedVideo(
    val id: Long,
    val uri: Uri,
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
)

/**
 * Reads the videos this app may see from every mounted MediaStore volume (internal storage,
 * SD cards, USB drives the system indexes). Only content URIs are used; no file paths.
 */
@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun volumes(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.getExternalVolumeNames(context).toList().ifEmpty { listOf(MediaStore.VOLUME_EXTERNAL) }
        } else {
            listOf("external")
        }

    fun collectionUri(volume: String): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.getContentUri(volume)
        else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    fun scan(): List<ScannedVideo> {
        val out = ArrayList<ScannedVideo>()
        for (volume in volumes()) {
            try {
                scanVolume(volume, out)
            } catch (e: SecurityException) {
                Log.w(TAG, "No access to volume $volume")
            } catch (e: IllegalArgumentException) {
                // Volume was unmounted between listing and querying (e.g. SD card removed).
                Log.w(TAG, "Volume $volume unavailable")
            }
        }
        return out
    }

    private fun scanVolume(volume: String, out: MutableList<ScannedVideo>) {
        val collection = collectionUri(volume)
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.DATE_TAKEN)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.Video.Media.ORIENTATION)
            }
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "${MediaStore.Video.Media.IS_PENDING} = 0" else null
        context.contentResolver.query(collection, projection, selection, null, null)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val addedSec = c.longOrNull(MediaStore.Video.Media.DATE_ADDED) ?: 0L
                out += ScannedVideo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    volume = volume,
                    displayName = c.stringOrNull(MediaStore.Video.Media.DISPLAY_NAME) ?: "video_$id",
                    title = c.stringOrNull(MediaStore.Video.Media.TITLE),
                    bucketId = c.longOrNull(MediaStore.Video.Media.BUCKET_ID),
                    bucketName = c.stringOrNull(MediaStore.Video.Media.BUCKET_DISPLAY_NAME),
                    relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.stringOrNull(MediaStore.Video.Media.RELATIVE_PATH) else null,
                    mimeType = c.stringOrNull(MediaStore.Video.Media.MIME_TYPE),
                    durationMs = c.longOrNull(MediaStore.Video.Media.DURATION)?.takeIf { it > 0 },
                    sizeBytes = c.longOrNull(MediaStore.Video.Media.SIZE),
                    width = c.intOrNull(MediaStore.Video.Media.WIDTH)?.takeIf { it > 0 },
                    height = c.intOrNull(MediaStore.Video.Media.HEIGHT)?.takeIf { it > 0 },
                    rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.intOrNull(MediaStore.Video.Media.ORIENTATION) else null,
                    dateAddedMs = addedSec * 1000,
                    dateModifiedMs = c.longOrNull(MediaStore.Video.Media.DATE_MODIFIED)?.times(1000),
                    dateTakenMs = c.longOrNull(MediaStore.Video.Media.DATE_TAKEN)?.takeIf { it > 0 },
                )
            }
        }
    }

    private fun Cursor.index(name: String) = getColumnIndex(name)
    private fun Cursor.stringOrNull(name: String): String? = index(name).let { if (it < 0 || isNull(it)) null else getString(it) }
    private fun Cursor.longOrNull(name: String): Long? = index(name).let { if (it < 0 || isNull(it)) null else getLong(it) }
    private fun Cursor.intOrNull(name: String): Int? = index(name).let { if (it < 0 || isNull(it)) null else getInt(it) }

    private companion object { const val TAG = "MediaStoreScanner" }
}
