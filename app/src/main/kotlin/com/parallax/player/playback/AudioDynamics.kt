package com.parallax.player.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.parallax.core.audio.AudioDelay
import com.parallax.core.audio.Dynamics
import com.parallax.core.audio.DynamicsMode
import com.parallax.core.audio.VoiceFocus
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * In-app dynamics on decoded PCM (16-bit or float, up to 8 channels): volume levelling, night
 * mode and, for stereo, voice focus. It stays in the chain so a change applies at once.
 */
@OptIn(UnstableApi::class)
class DynamicsProcessor : BaseAudioProcessor() {
    @Volatile var mode: DynamicsMode = DynamicsMode.OFF
    @Volatile var voiceFocus: Boolean = false

    private var dynamics: Dynamics? = null
    private var scratch = FloatArray(0)
    private val pair = FloatArray(2)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioFormat.NOT_SET
        if (inputAudioFormat.channelCount !in 1..8) return AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val f = inputAudioFormat
        dynamics = if (f.channelCount > 0) Dynamics(f.sampleRate, f.channelCount) else null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val out = replaceOutputBuffer(size)
        val m = mode
        val focus = voiceFocus && inputAudioFormat.channelCount == 2
        val d = dynamics
        if ((m == DynamicsMode.OFF && !focus) || d == null) {
            out.put(input)
            out.flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val samples = size / (if (isFloat) 4 else 2)
        if (scratch.size < samples) scratch = FloatArray(samples)
        val buf = scratch
        for (i in 0 until samples) buf[i] = if (isFloat) input.float else input.short / 32768f
        if (focus) {
            var i = 0
            while (i + 1 < samples) {
                VoiceFocus.apply(buf[i], buf[i + 1], 1f, pair)
                buf[i] = pair[0]; buf[i + 1] = pair[1]
                i += 2
            }
        }
        d.mode = m
        d.process(buf, samples / channels)
        for (i in 0 until samples) {
            if (isFloat) out.putFloat(buf[i]) else out.putShort((buf[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        }
        input.position(input.limit())
        out.flip()
    }
}

/**
 * Audio delay sync. After each flush (a seek or a new item) it adds silence to make the sound
 * later, or skips the start of the sound to make it earlier. A change takes effect at the next
 * flush, so the player seeks in place when the delay changes.
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor : BaseAudioProcessor() {
    @Volatile var delayMs: Int = 0

    private var pendingFrames = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        pendingFrames = AudioDelay.frames(delayMs, inputAudioFormat.sampleRate)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val frameBytes = inputAudioFormat.bytesPerFrame
        when {
            pendingFrames > 0 -> {
                val silence = (pendingFrames * frameBytes).toInt()
                pendingFrames = 0
                val out = replaceOutputBuffer(silence + size)
                repeat(silence) { out.put(0) }
                out.put(inputBuffer)
                out.flip()
            }
            pendingFrames < 0 -> {
                val drop = minOf(-pendingFrames * frameBytes, size.toLong()).toInt()
                pendingFrames += drop / frameBytes
                inputBuffer.position(inputBuffer.position() + drop)
                val out = replaceOutputBuffer(inputBuffer.remaining())
                out.put(inputBuffer)
                out.flip()
            }
            else -> {
                val out = replaceOutputBuffer(size)
                out.put(inputBuffer)
                out.flip()
            }
        }
    }
}
