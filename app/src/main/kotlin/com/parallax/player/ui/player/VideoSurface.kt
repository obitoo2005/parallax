package com.parallax.player.ui.player

import android.graphics.Bitmap
import android.view.SurfaceView
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import com.parallax.player.data.settings.VideoSurfaceKind
import com.parallax.player.playback.PlayerController

/**
 * The video output. TextureView allows frame capture (Moments, Ambient light); SurfaceView is
 * the battery- and HDR-friendly option, so capture-based features say they're unavailable there.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    controller: PlayerController,
    kind: VideoSurfaceKind,
    modifier: Modifier = Modifier,
    onTextureView: (TextureView?) -> Unit = {},
) {
    when (kind) {
        VideoSurfaceKind.TEXTURE -> {
            val ref = remember { ViewRef<TextureView>() }
            AndroidView(
                factory = { ctx -> TextureView(ctx).also { ref.view = it; onTextureView(it) } },
                modifier = modifier,
                update = { tv -> controller.player.setVideoTextureView(tv) },
            )
            DisposableEffect(Unit) {
                val grab: () -> android.graphics.Bitmap? = { ref.view?.takeIf { it.isAvailable }?.getBitmap() }
                // A tiny copy scaled on the GPU: copying the full picture every second stalled playback.
                val tiny: (Int, Int) -> android.graphics.Bitmap? = { w, h -> ref.view?.takeIf { it.isAvailable }?.getBitmap(w, h) }
                controller.frameGrabber = grab
                controller.tinyFrameGrabber = tiny
                onDispose {
                    // Only clear what this surface set: the mini player and the full player hand over to each other.
                    if (controller.frameGrabber === grab) controller.frameGrabber = null
                    if (controller.tinyFrameGrabber === tiny) controller.tinyFrameGrabber = null
                    ref.view?.let { controller.player.clearVideoTextureView(it) }
                    onTextureView(null)
                }
            }
        }
        VideoSurfaceKind.SURFACE -> {
            val ref = remember { ViewRef<SurfaceView>() }
            AndroidView(
                factory = { ctx -> SurfaceView(ctx).also { ref.view = it } },
                modifier = modifier,
                update = { sv -> controller.player.setVideoSurfaceView(sv) },
            )
            DisposableEffect(Unit) {
                onDispose { ref.view?.let { controller.player.clearVideoSurfaceView(it) } }
            }
        }
    }
}

private class ViewRef<T> { var view: T? = null }

/** Average colour of a small downscaled frame, for the ambient glow. */
fun averageColor(bitmap: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(bitmap, 16, 9, true)
    var r = 0L; var g = 0L; var b = 0L
    for (x in 0 until small.width) for (y in 0 until small.height) {
        val c = small.getPixel(x, y)
        r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF
    }
    val n = small.width * small.height
    if (small !== bitmap) small.recycle()
    return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
}
