package com.parallax.player.playback

import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Playback Time Machine: queue snapshots stored as JSON in checkpoints. */
object TimeMachine {
    const val KEEP_AUTOMATIC = 30

    @Serializable
    data class Entry(
        val uri: String,
        val title: String,
        val videoId: Long? = null,
        val startMs: Long? = null,
        val subtitleUri: String? = null,
        val endMs: Long? = null,
        val clipLabel: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(queue: List<QueueEntry>): String = json.encodeToString(
        queue.map { Entry(it.uri.toString(), it.title, it.videoId, it.startMs, it.subtitleUri?.toString(), it.endMs, it.clipLabel) },
    )

    /** Null when the JSON can't be read, so a damaged checkpoint is reported rather than half-restored. */
    fun decode(text: String): List<QueueEntry>? = runCatching {
        json.decodeFromString<List<Entry>>(text).map {
            QueueEntry(Uri.parse(it.uri), it.title, it.videoId, it.startMs, it.subtitleUri?.let(Uri::parse), it.endMs, it.clipLabel)
        }
    }.getOrNull()
}
