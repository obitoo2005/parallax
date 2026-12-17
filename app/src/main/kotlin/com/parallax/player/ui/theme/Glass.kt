package com.parallax.player.ui.theme

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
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
 * A liquid glass surface for bars, floating controls and sheets, after Apple's Liquid Glass.
 *
 * On Android 13 and newer the content behind it is bent at the rim like light through a thick
 * curved lens (with a faint colour fringe), made a little more vivid, then lightly blurred, so the
 * middle stays clear. Android 12 gets the blur and the extra colour without the bending. On top
 * sits a thin tint, a bright highlight along the rim where the light catches it, and a soft
 * inner glow. Without a backdrop or blur it falls back to a denser tint ([fallbackTint] if given).
 */
fun Modifier.glassSurface(
    palette: CinemaPalette,
    shape: Shape,
    blur: Dp = 10.dp,
    fallbackTint: Float? = null,
    elevation: Dp = 0.dp,
): Modifier = composed {
    val backdrop = LocalBackdrop.current
    val canBlur = palette.glass && backdrop != null && BlurSupported
    var position by androidx.compose.runtime.remember { mutableStateOf(Offset.Zero) }
    val tintAlpha = when {
        !palette.glass -> 1f
        // Dark glass sits over video and photos: a denser grey keeps skin tones from turning it brown.
        canBlur -> if (palette.isLight) 0.34f else 0.40f
        else -> fallbackTint ?: if (palette.isLight) 0.94f else 0.90f
    }
    val light = palette.isLight
    this
        .then(
            if (elevation > 0.dp) Modifier.shadow(
                elevation, shape, clip = false,
                ambientColor = Color.Black.copy(alpha = if (light) 0.10f else 0.4f),
                spotColor = Color.Black.copy(alpha = if (light) 0.16f else 0.5f),
            ) else Modifier,
        )
        .onGloballyPositioned { position = it.positionInWindow() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val clip = Path().apply { addOutline(outline) }
            val blurPx = blur.toPx()
            val radius = when (outline) {
                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                else -> 0f
            }
            val bezelPx = minOf(18.dp.toPx(), minOf(size.width, size.height) / 2f)
            val pad = (blurPx * 2 + 2).toInt()
            val glassW = size.width
            val glassH = size.height
            val blurLayer = if (canBlur && Build.VERSION.SDK_INT >= 31) obtainGraphicsLayer().apply {
                renderEffect = liquidEffect(
                    w = glassW, h = glassH, pad = pad.toFloat(), radius = radius,
                    blurPx = blurPx, bezelPx = bezelPx, refractPx = bezelPx * 0.9f, saturation = if (light) 1.55f else 1.15f,
                )
            } else null
            // Android 12 has no shaders for effects, so the bent rim is drawn from a second copy of the
            // backdrop, magnified around the middle and faded in towards the edge in a few soft steps.
            // Only on small glass (bars, buttons): on a whole sheet the extra blurred copy cost frames as it slid up.
            val edgeLayer = if (blurLayer != null && Build.VERSION.SDK_INT < 33 && minOf(size.width, size.height) < 140.dp.toPx()) obtainGraphicsLayer().apply {
                renderEffect = androidx.compose.ui.graphics.BlurEffect(blurPx * 1.4f + 1f, blurPx * 1.4f + 1f, androidx.compose.ui.graphics.TileMode.Clamp)
            } else null
            val edgeRings = if (edgeLayer != null) (1..3).map { step ->
                val inset = bezelPx * step / 3f
                Path().apply {
                    addOutline(outline)
                    val inner = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                inset, inset, size.width - inset, size.height - inset,
                                androidx.compose.ui.geometry.CornerRadius((radius - inset).coerceAtLeast(0f)),
                            ),
                        )
                    }
                    op(this, inner, androidx.compose.ui.graphics.PathOperation.Difference)
                }
            } else emptyList()
            val rim = Brush.linearGradient(
                0f to Color.White.copy(alpha = if (light) 1f else 0.62f),
                0.35f to Color.White.copy(alpha = if (light) 0.18f else 0.08f),
                0.65f to Color.White.copy(alpha = if (light) 0.10f else 0.04f),
                1f to Color.White.copy(alpha = if (light) 0.70f else 0.30f),
                start = Offset.Zero, end = Offset(size.width, size.height),
            )
            val glow = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (light) 0.45f else 0.14f),
                0.45f to Color.Transparent,
            )
            val depth = Brush.verticalGradient(
                0.6f to Color.Transparent,
                1f to Color.Black.copy(alpha = if (light) 0.04f else 0.14f),
            )
            val rimWidth = 1.6.dp.toPx()
            val glowWidth = 7.dp.toPx()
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
                    // The recorded screen has no background of its own, so lay the app's background
                    // first: otherwise the sharp page underneath shows straight through the glass.
                    drawOutline(outline, palette.background)
                    clipPath(clip) { drawLayer(blurLayer) }
                    if (edgeLayer != null) {
                        val cx = pad + size.width / 2f
                        val cy = pad + size.height / 2f
                        edgeLayer.record(size = IntSize(w.coerceAtLeast(1), h.coerceAtLeast(1))) {
                            // Magnify each way by about the rim's width, so a long bar doesn't pull a far-off
                            // patch of the picture to its ends.
                            val sx = (1f + 1.6f * bezelPx / size.width).coerceAtMost(1.14f)
                            val sy = (1f + 1.6f * bezelPx / size.height).coerceAtMost(1.14f)
                            scale(sx, sy, pivot = Offset(cx, cy)) {
                                translate(-offset.x + pad, -offset.y + pad) { drawLayer(src) }
                            }
                        }
                        edgeLayer.topLeft = androidx.compose.ui.unit.IntOffset(-pad, -pad)
                        edgeLayer.alpha = 0.42f
                        // Three overlapping rings: strongest right at the edge, fading inwards.
                        edgeRings.forEach { ring -> clipPath(ring) { drawLayer(edgeLayer) } }
                    }
                }
                drawOutline(outline, palette.glassTint.copy(alpha = tintAlpha))
                drawOutline(outline, depth)
                // Half of each stroke is clipped away, so these read as inner edges.
                drawOutline(outline, glow, style = Stroke(glowWidth))
                drawOutline(outline, rim, style = Stroke(rimWidth))
            }
        }
        .clip(shape)
}

private val LENS_SRC = """
    uniform shader content;
    uniform float2 size;
    uniform float pad;
    uniform float radius;
    uniform float bezel;
    uniform float bend;
    uniform float saturation;

    float box(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + r;
        return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
    }

    half4 main(float2 coord) {
        float2 half_size = size * 0.5;
        float2 rel = coord - pad - half_size;
        float d = box(rel, half_size, radius);
        float depth = clamp(-d / bezel, 0.0, 1.0);
        float edge = 1.0 - depth;
        // A curved rim: little bending in the middle, a lot right at the edge.
        float amount = bend * edge * edge * edge;
        float e = 1.0;
        float2 n = float2(
            box(rel + float2(e, 0.0), half_size, radius) - box(rel - float2(e, 0.0), half_size, radius),
            box(rel + float2(0.0, e), half_size, radius) - box(rel - float2(0.0, e), half_size, radius));
        n = n / max(length(n), 0.0001);
        float2 offs = -n * amount;
        half4 base = content.eval(coord + offs);
        half r = content.eval(coord + offs * 1.10).r;
        half b = content.eval(coord + offs * 0.90).b;
        half3 rgb = half3(r, base.g, b);
        half l = dot(rgb, half3(0.2126, 0.7152, 0.0722));
        rgb = mix(half3(l), rgb, half(saturation));
        return half4(rgb, base.a);
    }
"""

@RequiresApi(31)
private fun liquidEffect(
    w: Float, h: Float, pad: Float, radius: Float,
    blurPx: Float, bezelPx: Float, refractPx: Float, saturation: Float,
): androidx.compose.ui.graphics.RenderEffect {
    val inner: android.graphics.RenderEffect = if (Build.VERSION.SDK_INT >= 33) {
        lensEffect(w, h, pad, radius, bezelPx, refractPx, saturation)
    } else {
        val m = android.graphics.ColorMatrix().apply { setSaturation(saturation) }
        android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(m))
    }
    val effect = if (blurPx >= 1f) {
        val blurEffect = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP)
        // The lens first, then the blur over it.
        android.graphics.RenderEffect.createChainEffect(blurEffect, inner)
    } else inner
    return effect.asComposeRenderEffect()
}

@RequiresApi(33)
private fun lensEffect(
    w: Float, h: Float, pad: Float, radius: Float, bezelPx: Float, refractPx: Float, saturation: Float,
): android.graphics.RenderEffect {
    val shader = android.graphics.RuntimeShader(LENS_SRC).apply {
        setFloatUniform("size", w, h)
        setFloatUniform("pad", pad)
        setFloatUniform("radius", radius)
        setFloatUniform("bezel", bezelPx.coerceAtLeast(1f))
        setFloatUniform("bend", refractPx)
        setFloatUniform("saturation", saturation)
    }
    return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/** The squishy press of Apple's glass: a quick swell under the finger that springs back. */
fun Modifier.liquidPress(interactionSource: InteractionSource, pressedScale: Float = 1.08f): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (pressed && !reduce) pressedScale else 1f,
        spring(dampingRatio = 0.42f, stiffness = 420f),
        label = "liquidPress",
    )
    this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Standard icon sizes, so icons line up across screens. */
object IconSizes {
    val Small = 16.dp
    val Medium = 22.dp
    val Transport = 28.dp
    val Hero = 34.dp
}
