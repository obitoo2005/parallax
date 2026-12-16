package com.parallax.player.playback

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.parallax.core.audio.EqLevels

/** What the device's own audio effects offer for the current audio session. */
data class AudioFxInfo(
    val eqAvailable: Boolean = false,
    /** Centre frequency of each band, in hertz. */
    val bandHz: List<Int> = emptyList(),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val presets: List<String> = emptyList(),
    val loudnessAvailable: Boolean = false,
)

/**
 * The Android platform equalizer and loudness enhancer, attached to the player's audio session.
 * These are device effects: phones may not offer them, and the sound differs between devices.
 * They are kept apart from the in-app [StereoMixProcessor] so the app can say which is which.
 */
class AudioEffects {
    private var sessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null

    var info: AudioFxInfo = AudioFxInfo()
        private set

    /** Attaches to [id]; returns the new [info]. Failures leave that effect marked unavailable. */
    fun attach(id: Int): AudioFxInfo {
        if (id == sessionId && (equalizer != null || loudness != null)) return info
        release()
        sessionId = id
        if (id <= 0) return AudioFxInfo().also { info = it }
        val eq = runCatching { Equalizer(0, id) }.getOrNull()
        equalizer = eq
        loudness = runCatching { LoudnessEnhancer(id) }.getOrNull()
        info = if (eq != null) {
            runCatching {
                val range = eq.bandLevelRange
                AudioFxInfo(
                    eqAvailable = true,
                    bandHz = (0 until eq.numberOfBands).map { b -> eq.getCenterFreq(b.toShort()) / 1000 },
                    minLevelMb = range[0].toInt(),
                    maxLevelMb = range[1].toInt(),
                    presets = (0 until eq.numberOfPresets).map { pIdx -> eq.getPresetName(pIdx.toShort()) },
                    loudnessAvailable = loudness != null,
                )
            }.getOrElse { AudioFxInfo(loudnessAvailable = loudness != null) }
        } else AudioFxInfo(loudnessAvailable = loudness != null)
        return info
    }

    fun apply(eqEnabled: Boolean, eqLevels: String, loudnessGainMb: Int) {
        equalizer?.let { eq ->
            runCatching {
                val levels = EqLevels.decode(eqLevels, info.bandHz.size, info.minLevelMb, info.maxLevelMb)
                levels.forEachIndexed { b, mb -> eq.setBandLevel(b.toShort(), mb.toShort()) }
                eq.enabled = eqEnabled
            }
        }
        loudness?.let { le ->
            runCatching {
                le.setTargetGain(loudnessGainMb.coerceIn(0, MAX_LOUDNESS_MB))
                le.enabled = loudnessGainMb > 0
            }
        }
    }

    /** The band levels a device preset sets, read without changing the saved levels. */
    fun presetLevels(index: Int): List<Int>? {
        val eq = equalizer ?: return null
        return runCatching {
            eq.usePreset(index.toShort())
            (0 until eq.numberOfBands).map { b -> eq.getBandLevel(b.toShort()).toInt() }
        }.getOrNull()
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        loudness = null
    }

    companion object {
        /** Ten decibels at most; louder audio can harm hearing. */
        const val MAX_LOUDNESS_MB = 1000
    }
}
