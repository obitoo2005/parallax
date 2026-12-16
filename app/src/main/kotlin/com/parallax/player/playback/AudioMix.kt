package com.parallax.player.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.parallax.core.audio.StereoMix
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real in-app processing of decoded stereo audio: balance, mono and channel swap. It stays in the
 * chain for every stereo PCM stream so a change applies at once, without reloading. Other channel
 * layouts pass through untouched.
 */
@OptIn(UnstableApi::class)
class StereoMixProcessor : BaseAudioProcessor() {
    @Volatile private var gains: FloatArray = StereoMix().gains()

    var mix: StereoMix = StereoMix()
        set(value) {
            field = value
            gains = value.gains()
        }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.channelCount != 2) return AudioFormat.NOT_SET
        val enc = inputAudioFormat.encoding
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return AudioFormat.NOT_SET
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val out = replaceOutputBuffer(size)
        val g = gains
        if (this.inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (input.remaining() >= 8) {
                val l = input.float
                val r = input.float
                out.putFloat(g[0] * l + g[1] * r)
                out.putFloat(g[2] * l + g[3] * r)
            }
        } else {
            while (input.remaining() >= 4) {
                val l = input.short.toFloat()
                val r = input.short.toFloat()
                out.putShort((g[0] * l + g[1] * r).coerceIn(-32768f, 32767f).toInt().toShort())
                out.putShort((g[2] * l + g[3] * r).coerceIn(-32768f, 32767f).toInt().toShort())
            }
        }
        input.position(input.limit())
        out.flip()
    }
}
