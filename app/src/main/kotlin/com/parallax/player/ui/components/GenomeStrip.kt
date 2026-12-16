package com.parallax.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.parallax.core.analysis.Genome

/**
 * The Video Genome strip: each cell is the measured average color of its share of the video, the
 * bar under it is motion, the thin mark above it is audio activity, and a tick marks a scene start.
 */
@Composable
fun GenomeStrip(genome: Genome, description: String, modifier: Modifier = Modifier, height: Dp = 28.dp, accent: Color = Color.White) {
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val cells = genome.cells
        if (cells.isEmpty()) return@Canvas
        val w = size.width / cells.size
        val colorH = size.height * 0.68f
        val barH = size.height - colorH
        cells.forEachIndexed { i, c ->
            val x = i * w
            drawRect(Color(c.red.coerceIn(0f, 1f), c.green.coerceIn(0f, 1f), c.blue.coerceIn(0f, 1f)), Offset(x, 0f), Size(w + 0.5f, colorH))
            val mh = barH * c.motion.coerceIn(0f, 1f)
            if (mh > 0f) drawRect(accent.copy(alpha = 0.7f), Offset(x, size.height - mh), Size(w * 0.85f, mh))
            c.audio?.let { a -> drawRect(Color.White.copy(alpha = 0.25f + 0.6f * a.coerceIn(0f, 1f)), Offset(x, 0f), Size(w * a.coerceIn(0f, 1f), 2.dp.toPx())) }
            if (c.sceneStart) drawRect(Color.Black.copy(alpha = 0.6f), Offset(x, 0f), Size(1.dp.toPx(), colorH))
        }
    }
}
