package com.parallax.player.capability

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import androidx.core.content.getSystemService
import android.hardware.display.DisplayManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DecoderInfo(
    val name: String,
    val mime: String,
    val hardware: Boolean,
    val maxWidth: Int?,
    val maxHeight: Int?,
    val maxFps: Int?,
    val supportsHdr10: Boolean,
)

data class CapabilityReport(
    val decoders: List<DecoderInfo>,
    val hdrTypes: List<String>,
    val displayRefreshRates: List<Float>,
    val sdkInt: Int,
    val pictureInPicture: Boolean,
) {
    fun hasHardwareDecoder(mime: String) = decoders.any { it.mime.equals(mime, true) && it.hardware }
    fun hasAnyDecoder(mime: String) = decoders.any { it.mime.equals(mime, true) }
}

/**
 * The capability registry: what this device can actually decode and display. Features that
 * depend on hardware read from here instead of assuming.
 */
@Singleton
class DeviceCapabilities @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val report: CapabilityReport by lazy { build() }

    private fun build(): CapabilityReport {
        val decoders = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { !it.isEncoder }
            .flatMap { info ->
                info.supportedTypes.filter { it.startsWith("video/") }.map { type -> describe(info, type) }
            }
            .sortedWith(compareBy({ it.mime }, { !it.hardware }, { it.name }))

        val display = context.getSystemService<DisplayManager>()?.getDisplay(Display.DEFAULT_DISPLAY)
        val hdr = mutableListOf<String>()
        @Suppress("DEPRECATION")
        display?.hdrCapabilities?.supportedHdrTypes?.forEach { t ->
            hdr += when (t) {
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
                else -> "Type $t"
            }
        }
        val rates = display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted().orEmpty()
        return CapabilityReport(
            decoders = decoders,
            hdrTypes = hdr.distinct(),
            displayRefreshRates = rates,
            sdkInt = Build.VERSION.SDK_INT,
            pictureInPicture = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE),
        )
    }

    private fun describe(info: MediaCodecInfo, type: String): DecoderInfo {
        val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull()
        val video = caps?.videoCapabilities
        val hardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isHardwareAccelerated
        else !(info.name.startsWith("OMX.google.") || info.name.startsWith("c2.android.") || info.name.contains("sw", true))
        val hdr10 = caps?.profileLevels?.any { pl ->
            when (type) {
                "video/hevc" -> pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                "video/x-vnd.on2.vp9" -> pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile3HDR
                "video/av01" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    (pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 ||
                        pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus)
                else -> false
            }
        } ?: false
        return DecoderInfo(
            name = info.name,
            mime = type,
            hardware = hardware,
            maxWidth = video?.supportedWidths?.upper,
            maxHeight = video?.supportedHeights?.upper,
            maxFps = video?.supportedFrameRates?.upper,
            supportsHdr10 = hdr10,
        )
    }
}
