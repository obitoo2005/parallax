package com.parallax.player.studio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.effect.Presentation
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.parallax.core.format.Formatters
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Where an export ended up. The original is never touched. */
data class StudioOutput(val uri: Uri, val displayName: String, val relativePath: String)

class StudioException(message: String) : Exception(message)

/**
 * Real Studio exports: trim and audio extraction through Media3 Transformer, contact sheets
 * through MediaMetadataRetriever. Every output is a new file in shared storage; nothing is
 * overwritten or deleted.
 */
@Singleton
@OptIn(UnstableApi::class)
class StudioEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Trims [uri] to [startMs, endMs) and saves an MP4 in Movies/Parallax. */
    suspend fun trim(uri: Uri, baseName: String, startMs: Long, endMs: Long, onProgress: (Int) -> Unit): StudioOutput {
        require(endMs > startMs) { "End must be after start" }
        val item = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
            )
            .build()
        val edited = EditedMediaItem.Builder(item).build()
        val temp = File(context.cacheDir, "studio_${System.currentTimeMillis()}.mp4")
        try {
            runTransformer(temp, audioOnly = false, onProgress = onProgress) { t, path -> t.start(edited, path) }
            val name = "${safe(baseName)}_trim_${stamp(startMs)}-${stamp(endMs)}.mp4"
            return publish(temp, name, "video/mp4", MediaStore.Video.Media.getContentUri(volume()), "${Environment.DIRECTORY_MOVIES}/Last Player")
        } finally {
            temp.delete()
        }
    }

    /** Extracts the audio of [uri] (optionally a range) to an AAC .m4a in Music/Parallax. */
    suspend fun extractAudio(uri: Uri, baseName: String, startMs: Long?, endMs: Long?, onProgress: (Int) -> Unit): StudioOutput {
        val builder = MediaItem.Builder().setUri(uri)
        if (startMs != null || endMs != null) {
            val clip = MediaItem.ClippingConfiguration.Builder()
            startMs?.let { clip.setStartPositionMs(it) }
            endMs?.let { clip.setEndPositionMs(it) }
            builder.setClippingConfiguration(clip.build())
        }
        val edited = EditedMediaItem.Builder(builder.build()).setRemoveVideo(true).build()
        val temp = File(context.cacheDir, "studio_${System.currentTimeMillis()}.m4a")
        try {
            runTransformer(temp, audioOnly = true, onProgress = onProgress) { t, path -> t.start(edited, path) }
            val name = "${safe(baseName)}_audio.m4a"
            return publish(temp, name, "audio/mp4", MediaStore.Audio.Media.getContentUri(volume()), "${Environment.DIRECTORY_MUSIC}/Last Player")
        } finally {
            temp.delete()
        }
    }

    /** One range of a source video for [joinSegments]. Null ends mean the start or end of the video. */
    data class Segment(val uri: Uri, val startMs: Long?, val endMs: Long?)

    /**
     * Joins [segments] into one new MP4 in Movies/Parallax: a temporal playlist exported as a real
     * video. Every segment is scaled to fit [width]×[height] with black bars where shapes differ,
     * and HDR sources are converted to SDR so they can be joined. Videos without sound get silence.
     */
    suspend fun joinSegments(
        segments: List<Segment>,
        baseName: String,
        width: Int,
        height: Int,
        anyHdr: Boolean,
        onProgress: (Int) -> Unit,
    ): StudioOutput {
        require(segments.isNotEmpty()) { "Nothing to export" }
        val w = (width.coerceIn(160, 3840) / 2) * 2
        val h = (height.coerceIn(160, 3840) / 2) * 2
        val fit = Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)))
        val items = segments.map { seg ->
            val builder = MediaItem.Builder().setUri(seg.uri)
            if (seg.startMs != null || seg.endMs != null) {
                val clip = MediaItem.ClippingConfiguration.Builder()
                seg.startMs?.let { clip.setStartPositionMs(it) }
                seg.endMs?.let { clip.setEndPositionMs(it) }
                builder.setClippingConfiguration(clip.build())
            }
            EditedMediaItem.Builder(builder.build()).setEffects(fit).build()
        }
        val composition = Composition.Builder(EditedMediaItemSequence.withAudioAndVideoFrom(items)).apply {
            if (anyHdr) setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        }.build()
        val temp = File(context.cacheDir, "studio_${System.currentTimeMillis()}.mp4")
        try {
            runTransformer(temp, audioOnly = false, onProgress = onProgress) { t, path -> t.start(composition, path) }
            val name = "${safe(baseName)}_playlist.mp4"
            return publish(temp, name, "video/mp4", MediaStore.Video.Media.getContentUri(volume()), "${Environment.DIRECTORY_MOVIES}/Last Player")
        } finally {
            temp.delete()
        }
    }

    /** Builds a contact sheet of [columns]×[rows] frames with timestamps and saves a JPEG in Pictures/Parallax. */
    suspend fun contactSheet(uri: Uri, baseName: String, columns: Int, rows: Int, onProgress: (Int) -> Unit): StudioOutput =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: throw StudioException("Duration unavailable")
                val count = columns * rows
                val cellW = 480
                var cellH = 270
                val frames = ArrayList<Pair<Long, Bitmap?>>(count)
                for (i in 0 until count) {
                    coroutineContext.ensureActive()
                    val t = duration * (i + 1) / (count + 1)
                    val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, cellW, cellW)
                    } else {
                        retriever.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                    if (i == 0 && frame != null && frame.width > 0) cellH = (cellW * frame.height / frame.width).coerceIn(120, 900)
                    frames += t to frame
                    onProgress(((i + 1) * 90) / count)
                }
                val gap = 8
                val header = 56
                val sheet = Bitmap.createBitmap(columns * cellW + (columns + 1) * gap, header + rows * cellH + (rows + 1) * gap, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheet)
                canvas.drawColor(Color.BLACK)
                val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 28f; typeface = Typeface.DEFAULT_BOLD }
                canvas.drawText("$baseName · ${Formatters.duration(duration)}", gap.toFloat(), 38f, title)
                val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 22f; typeface = Typeface.MONOSPACE; setShadowLayer(4f, 0f, 0f, Color.BLACK) }
                frames.forEachIndexed { i, (t, bmp) ->
                    val x = gap + (i % columns) * (cellW + gap)
                    val y = header + gap + (i / columns) * (cellH + gap)
                    if (bmp != null) {
                        canvas.drawBitmap(bmp, null, android.graphics.Rect(x, y, x + cellW, y + cellH), null)
                        bmp.recycle()
                    }
                    canvas.drawText(Formatters.duration(t), x + 10f, y + cellH - 12f, stampPaint)
                }
                val name = "${safe(baseName)}_contact_sheet.jpg"
                val out = insert(name, "image/jpeg", MediaStore.Images.Media.getContentUri(volume()), "${Environment.DIRECTORY_PICTURES}/Last Player") { stream ->
                    sheet.compress(Bitmap.CompressFormat.JPEG, 90, stream)
                }
                sheet.recycle()
                onProgress(100)
                out
            } finally {
                retriever.release()
            }
        }

    // Transformer must run on a thread with a Looper; the main thread is used and progress is polled.
    private suspend fun runTransformer(output: File, audioOnly: Boolean, onProgress: (Int) -> Unit, start: (Transformer, String) -> Unit) =
        withContext(Dispatchers.Main) {
            coroutineScope {
                val done = CompletableDeferred<Unit>()
                val builder = Transformer.Builder(context)
                if (audioOnly) builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
                val transformer = builder.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        done.completeExceptionally(StudioException(exportException.message ?: "Export failed (${exportException.errorCodeName})"))
                    }
                }).build()
                start(transformer, output.absolutePath)
                val poller = launch {
                    val holder = ProgressHolder()
                    while (isActive) {
                        if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress.coerceIn(0, 99))
                        delay(250)
                    }
                }
                try {
                    done.await()
                    onProgress(99)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    transformer.cancel()
                    throw e
                } finally {
                    poller.cancel()
                }
            }
        }

    private suspend fun publish(file: File, name: String, mime: String, collection: Uri, relativePath: String): StudioOutput =
        withContext(Dispatchers.IO) {
            insert(name, mime, collection, relativePath) { out -> file.inputStream().use { it.copyTo(out) } }
        }

    /** Inserts a new pending MediaStore entry, writes it, then publishes it. */
    private fun insert(name: String, mime: String, collection: Uri, relativePath: String, write: (OutputStream) -> Unit): StudioOutput {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Android 8–9 would need the legacy storage write permission; not supported yet.
            throw StudioException("Saving Studio exports needs Android 10 or newer")
        }
        val uri = resolver.insert(collection, values) ?: throw StudioException("Couldn't create the output file")
        try {
            resolver.openOutputStream(uri)?.use(write) ?: throw StudioException("Couldn't write the output file")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // remove only our own half-written entry
            throw e
        }
        return StudioOutput(uri, name, relativePath)
    }

    private fun volume(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.VOLUME_EXTERNAL_PRIMARY else "external"

    private fun safe(s: String) = s.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(60).trim().ifEmpty { "video" }
    private fun stamp(ms: Long) = Formatters.duration(ms).replace(':', '.')
}
