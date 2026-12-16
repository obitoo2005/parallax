package com.parallax.player.data.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import com.parallax.player.vault.VAULT_SCHEME
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.max

/**
 * One frame of a video to show as a picture. Loaded by [VideoFrameFetcher], which keeps the
 * decoded frame as a small JPEG in the thumbnail cache, so a frame is only pulled out of the
 * video once instead of on every launch and every scroll.
 */
data class VideoFrame(val uri: Uri, val frameMs: Long, val exact: Boolean = false)

/** Rounds a wanted size up to a few fixed steps, so near sizes share one cached frame. */
internal fun frameBucket(widthPx: Int, heightPx: Int, exact: Boolean): Int {
    val want = max(widthPx, heightPx).coerceAtLeast(1)
    val cap = if (exact) 1280 else 640
    return when {
        want <= 256 -> 256
        want <= 384 -> 384
        want <= 640 -> 640
        else -> cap
    }.coerceAtMost(cap)
}

class VideoFrameKeyer : Keyer<VideoFrame> {
    override fun key(data: VideoFrame, options: Options): String {
        val bucket = frameBucket(options.size.width.pxOrElse { 640 }, options.size.height.pxOrElse { 640 }, data.exact)
        return "vf1|${data.uri}|${data.frameMs}|${if (data.exact) 1 else 0}|$bucket"
    }
}

class VideoFrameFetcher(
    private val data: VideoFrame,
    private val options: Options,
    private val imageLoader: ImageLoader,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bucket = frameBucket(options.size.width.pxOrElse { 640 }, options.size.height.pxOrElse { 640 }, data.exact)
        val key = "vf1|${data.uri}|${data.frameMs}|${if (data.exact) 1 else 0}|$bucket"
        val cache = imageLoader.diskCache

        cache?.openSnapshot(key)?.let { snapshot ->
            return SourceFetchResult(ImageSource(snapshot.data, cache.fileSystem, key, snapshot), "image/jpeg", DataSource.DISK)
        }

        // Pulling a frame starts a video decoder. Only a few at a time, so scrolling a long grid
        // doesn't start dozens at once and starve the screen and the player.
        val bitmap = DECODERS.withPermit { decode(bucket) }
            ?: error("No frame at ${data.frameMs} ms")

        if (cache != null) {
            val editor = cache.openEditor(key)
            if (editor != null) {
                try {
                    cache.fileSystem.write(editor.data) {
                        val bytes = java.io.ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bytes)
                        write(bytes.toByteArray())
                    }
                    val snapshot = editor.commitAndOpenSnapshot()
                    if (snapshot != null) {
                        bitmap.recycle()
                        return SourceFetchResult(ImageSource(snapshot.data, cache.fileSystem, key, snapshot), "image/jpeg", DataSource.DISK)
                    }
                } catch (e: Exception) {
                    editor.abort()
                }
            }
        }
        return ImageFetchResult(bitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    private fun decode(box: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(options.context, data.uri)
            val us = data.frameMs.coerceAtLeast(0) * 1000
            val option = if (data.exact) MediaMetadataRetriever.OPTION_CLOSEST else MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(us, option, box, box)
            } else {
                retriever.getFrameAtTime(us, option)?.let { scaleDown(it, box) }
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDown(src: Bitmap, box: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= box) return src
        val f = box.toFloat() / longest
        val out = Bitmap.createScaledBitmap(src, (src.width * f).toInt().coerceAtLeast(1), (src.height * f).toInt().coerceAtLeast(1), true)
        if (out !== src) src.recycle()
        return out
    }

    class Factory : Fetcher.Factory<VideoFrame> {
        override fun create(data: VideoFrame, options: Options, imageLoader: ImageLoader): Fetcher? {
            // Private Space videos are never decoded or cached here.
            if (data.uri.scheme == VAULT_SCHEME) return null
            return VideoFrameFetcher(data, options, imageLoader)
        }
    }

    private companion object {
        val DECODERS = Semaphore(2)
    }
}
