package com.parallax.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.parallax.core.timeline.TimeRange

/**
 * Ghost Timeline: where you have already watched (solid), what you skipped (track), and how
 * often each part was replayed (taller marks). Drawn from recorded history only.
 */
@Composable
fun GhostTimeline(
    durationMs: Long,
    watched: List<TimeRange>,
    heat: IntArray?,
    accent: Color,
    track: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(18.dp)) {
        if (durationMs <= 0) return@Canvas
        val barH = 4.dp.toPx()
        val y = size.height - barH
        val r = CornerRadius(barH / 2)
        drawRoundRect(track, Offset(0f, y), Size(size.width, barH), r)
        watched.forEach { range ->
            val x0 = size.width * (range.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val x1 = size.width * (range.endMs.toFloat() / durationMs).coerceIn(0f, 1f)
            if (x1 > x0) drawRoundRect(accent.copy(alpha = 0.75f), Offset(x0, y), Size(x1 - x0, barH), r)
        }
        if (heat != null && heat.isNotEmpty()) {
            val max = heat.max().coerceAtLeast(1)
            if (heat.max() > 1) {
                val w = size.width / heat.size
                heat.forEachIndexed { i, v ->
                    if (v > 1) {
                        val h = (size.height - barH - 2.dp.toPx()) * (v.toFloat() / max)
                        drawRect(accent.copy(alpha = 0.45f), Offset(i * w, y - h - 1.dp.toPx()), Size(w * 0.8f, h))
                    }
                }
            }
        }
    }
}
