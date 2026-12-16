package com.parallax.player.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Passes sound through unchanged and, while something on screen is watching, keeps the latest
 * samples of the first two channels for the spectrum and level meters. It sits at the end of the
 * in-app chain, so it sees the sound after balance, levelling and delay. The audio output buffers
 * a little more, so the picture can run slightly ahead of what is heard.
 */
@OptIn(UnstableApi::class)
class AudioTapProcessor : BaseAudioProcessor() {
    private val watchers = AtomicInteger(0)
    private val lock = Any()
    private val left = FloatArray(RING)
    private val right = FloatArray(RING)
    private var write = 0
    private var lastWriteNanos = 0L

    @Volatile var sampleRate: Int = 0; private set
    @Volatile var channelCount: Int = 0; private set

    fun watch() { watchers.incrementAndGet() }
    fun unwatch() { watchers.updateAndGet { (it - 1).coerceAtLeast(0) } }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioFormat.NOT_SET
        if (inputAudioFormat.channelCount !in 1..8) return AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        synchronized(lock) { left.fill(0f); right.fill(0f); write = 0; lastWriteNanos = 0L }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        if (watchers.get() > 0) copy(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
        val out = replaceOutputBuffer(size)
        out.put(inputBuffer)
        out.flip()
    }

    private fun copy(view: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytes = if (isFloat) 4 else 2
        val frames = view.remaining() / (bytes * channels)
        synchronized(lock) {
            for (f in 0 until frames) {
                val base = view.position()
                val l = if (isFloat) view.getFloat(base) else view.getShort(base) / 32768f
                val r = if (channels > 1) (if (isFloat) view.getFloat(base + bytes) else view.getShort(base + bytes) / 32768f) else l
                left[write] = l; right[write] = r
                write = (write + 1) and (RING - 1)
                view.position(base + bytes * channels)
            }
            lastWriteNanos = System.nanoTime()
        }
    }

    /**
     * Copies the latest [count] samples of each side into [l] and [r]. Returns false when no sound
     * has passed for a moment (paused, silent track, or nothing playing).
     */
    fun snapshot(l: FloatArray, r: FloatArray, count: Int): Boolean = synchronized(lock) {
        if (lastWriteNanos == 0L || System.nanoTime() - lastWriteNanos > STALE_NANOS) return false
        var i = (write - count) and (RING - 1)
        for (k in 0 until count) { l[k] = left[i]; r[k] = right[i]; i = (i + 1) and (RING - 1) }
        true
    }

    companion object {
        const val RING = 8192
        private const val STALE_NANOS = 250_000_000L
    }
}
