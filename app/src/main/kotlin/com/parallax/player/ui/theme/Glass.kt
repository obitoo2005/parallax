package com.parallax.player.ui.theme

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.compositionLocalOf

/**
 * What glass surfaces see through. The content they float over is drawn into [layer] once per
 * frame by [backdropSource]; glass then draws that layer again, blurred, behind itself. Real blur
 * needs Android 12 (RenderEffect); older phones get a denser frosted tint instead.
 */
@Stable
class BackdropState {
    internal var layer: GraphicsLayer? = null
    internal var origin by mutableStateOf(Offset.Zero)
    /** Bumped every time the source draws, so glass above it redraws too. */
    internal var frame by mutableLongStateOf(0L)
}

/**
 * The backdrop glass in this part of the tree may blur. Null inside the source itself: a surface
 * can't blur the content it is part of.
 */
val LocalBackdrop = compositionLocalOf<BackdropState?> { null }

val BlurSupported: Boolean get() = Build.VERSION.SDK_INT >= 31

/** Records this content so glass laid over it can blur it. */
fun Modifier.backdropSource(state: BackdropState): Modifier = this
    .onGloballyPositioned { state.origin = it.positionInWindow() }
    .drawWithCache {
        val layer = obtainGraphicsLayer()
        state.layer = layer
        onDrawWithContent {
            layer.record { this@onDrawWithContent.drawContent() }
            drawLayer(layer)
            state.frame++
        }
    }

/**
 * A frosted glass surface for bars, floating controls and sheets: the content behind it, blurred
 * (Android 12+), under a soft tint that is a little brighter at the top, with a fine highlight
 * edge. Without a backdrop or blur it falls back to a denser tint of the same colour.
 */
fun Modifier.glassSurface(palette: CinemaPalette, shape: Shape, blur: Dp = 28.dp, tintAlpha: Float? = null): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val canBlur = palette.glass && backdrop != null && BlurSupported
    var position by androidx.compose.runtime.remember { mutableStateOf(Offset.Zero) }
    val edge = if (palette.isLight) Color.White else Color.White
    val tintAlpha = tintAlpha ?: when {
        !palette.glass -> 1f
        canBlur -> if (palette.isLight) 0.62f else 0.55f
        else -> if (palette.isLight) 0.94f else 0.90f
    }
    this
        .onGloballyPositioned { position = it.positionInWindow() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val clip = Path().apply { addOutline(outline) }
            val blurPx = blur.toPx()
            val pad = (blurPx * 2).toInt()
            val blurLayer = if (canBlur) obtainGraphicsLayer().apply {
                renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
            } else null
            val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (palette.isLight) 0.35f else 0.10f), Color.Transparent))
            onDrawBehind {
                val src = backdrop?.layer
                if (blurLayer != null && backdrop != null && src != null) {
                    // Reading the frame counter redraws this glass whenever the content behind it changes.
                    @Suppress("UNUSED_VARIABLE") val tick = backdrop.frame
                    val offset = position - backdrop.origin
                    val w = size.width.toInt() + pad * 2
                    val h = size.height.toInt() + pad * 2
                    blurLayer.record(size = IntSize(w.coerceAtLeast(1), h.coerceAtLeast(1))) {
                        translate(-offset.x + pad, -offset.y + pad) { drawLayer(src) }
                    }
                    blurLayer.topLeft = androidx.compose.ui.unit.IntOffset(-pad, -pad)
                    clipPath(clip) { drawLayer(blurLayer) }
                }
                drawOutline(outline, palette.glassTint.copy(alpha = tintAlpha))
                drawOutline(outline, sheen)
            }
        }
        .clip(shape)
        .border(
            0.75.dp,
            Brush.verticalGradient(listOf(edge.copy(alpha = if (palette.isLight) 0.85f else 0.22f), edge.copy(alpha = if (palette.isLight) 0.25f else 0.04f))),
            shape,
        )
}

/** Standard icon sizes, so icons line up across screens. */
object IconSizes {
    val Small = 16.dp
    val Medium = 22.dp
    val Transport = 28.dp
    val Hero = 34.dp
}
