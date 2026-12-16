package com.parallax.player.playback

import android.content.Context
import androidx.annotation.MainThread
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultDataSource
import com.parallax.player.vault.RoutingDataSource
import com.parallax.player.vault.Vault
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the single ExoPlayer instance for the whole app. The playback service wraps it in a
 * MediaSession; screens use it through [PlayerController]. One instance means no duplicate
 * players or leaked surfaces when moving between the full player, the mini-player and PiP.
 */
@Singleton
class PlayerHolder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: Vault,
) {
    private var instance: ExoPlayer? = null

    /** In-app stereo processing (balance, mono, swap), shared by every stream the player plays. */
    val stereoMix = StereoMixProcessor()

    /** In-app volume levelling, night mode and voice focus. */
    val dynamics = DynamicsProcessor()

    /** Audio delay sync, applied after each seek. */
    val audioDelay = AudioDelayProcessor()

    /** Copies the processed sound for the spectrum and level meters while they are on screen. */
    val audioTap = AudioTapProcessor()

    val isCreated: Boolean get() = instance != null

    val player: ExoPlayer
        @MainThread get() = instance ?: create().also { instance = it }

    @OptIn(UnstableApi::class)
    private fun create(): ExoPlayer {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf<AudioProcessor>(stereoMix, dynamics, audioDelay, audioTap))
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
        }
            // If the preferred hardware decoder fails to initialise, try the next one instead of failing.
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        return ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(RoutingDataSource.Factory(DefaultDataSource.Factory(context), vault), extractors))
            .setTrackSelector(DefaultTrackSelector(context))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }

    @MainThread
    fun release() {
        instance?.release()
        instance = null
    }
}
