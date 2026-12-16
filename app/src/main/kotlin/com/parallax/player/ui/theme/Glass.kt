package com.parallax.player.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * A frosted glass surface for bars and floating controls: a soft translucent fill that is a
 * little brighter at the top, and a fine highlight edge that fades downwards. Palettes without
 * [CinemaPalette.glass] get their ordinary raised surface instead.
 */
fun Modifier.glassSurface(palette: CinemaPalette, shape: Shape): Modifier {
    if (!palette.glass) return this.clip(shape).background(palette.surfaceRaised)
    val tint = if (palette.isLight) Color.Black else Color.White
    return this
        .clip(shape)
        .background(palette.surface.copy(alpha = 0.72f))
        .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.10f), tint.copy(alpha = 0.03f))))
        .border(0.75.dp, Brush.verticalGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.06f))), shape)
}

/** Standard icon sizes, so icons line up across screens. */
object IconSizes {
    val Small = 16.dp
    val Medium = 22.dp
    val Transport = 28.dp
    val Hero = 38.dp
}
