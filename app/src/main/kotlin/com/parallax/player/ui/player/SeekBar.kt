package com.parallax.player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.parallax.core.timeline.TimeRange
import com.parallax.player.ui.theme.LocalPalette

/**
 * The player's seek bar with the Ghost Timeline drawn in: already-watched ranges, Moment
 * markers and the A-B loop region, all from real history.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    watched: List<TimeRange>,
    markers: List<Long>,
    abStart: Long?,
    abEnd: Long?,
    onPreview: (Long) -> Unit,
    onCommit: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Time Microscope at a position. Null where it isn't offered. */
    onLongPress: ((Long) -> Unit)? = null,
    longPressLabel: String? = null,
) {
    val longPress by rememberUpdatedState(onLongPress)
    val accent = LocalPalette.current.accent
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf(false) }
    var dragMs by remember { mutableStateOf(0L) }
    val duration by rememberUpdatedState(durationMs)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)

    fun msAt(x: Float, width: Float): Long {
        if (duration <= 0 || width <= 0f) return 0
        val f = (x / width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
        return (f * duration).toLong()
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .semantics {
                val total = durationMs.coerceAtLeast(1).toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo(positionMs.toFloat(), 0f..total)
                setProgress { target -> commit(target.toLong()); true }
                if (onLongPress != null) onLongClick(longPressLabel) { longPress?.invoke(positionMs); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { offset -> longPress?.invoke(msAt(offset.x, size.width.toFloat())) },
                    onTap = { offset -> commit(msAt(offset.x, size.width.toFloat())) },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragging = true; dragMs = msAt(o.x, size.width.toFloat()); preview(dragMs) },
                    onDragEnd = { dragging = false; commit(dragMs) },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        dragMs = msAt(change.position.x, size.width.toFloat())
                        preview(dragMs)
                        change.consume()
                    },
                )
            },
    ) {
        if (durationMs <= 0) return@Canvas
        val w = size.width
        val cy = size.height / 2
        val h = if (dragging) 6.dp.toPx() else 4.dp.toPx()
        val r = CornerRadius(h / 2)
        fun x(ms: Long): Float {
            val f = (ms.toFloat() / durationMs).coerceIn(0f, 1f)
            return if (rtl) w * (1f - f) else w * f
        }
        fun span(a: Long, b: Long, color: Color, height: Float = h) {
            val x0 = minOf(x(a), x(b)); val x1 = maxOf(x(a), x(b))
            if (x1 > x0) drawRoundRect(color, Offset(x0, cy - height / 2), Size(x1 - x0, height), CornerRadius(height / 2))
        }
        drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(0f, cy - h / 2), Size(w, h), r)
        span(0, bufferedMs, Color.White.copy(alpha = 0.22f))
        watched.forEach { span(it.startMs, it.endMs, accent.copy(alpha = 0.32f)) }
        if (abStart != null) {
            span(abStart, abEnd ?: positionMs, Color.White.copy(alpha = 0.35f), h * 2.2f)
        }
        val pos = if (dragging) dragMs else positionMs
        span(0, pos, accent)
        markers.forEach { m ->
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(x(m), cy - h - 3.dp.toPx()))
        }
        drawCircle(accent, radius = if (dragging) 9.dp.toPx() else 7.dp.toPx(), center = Offset(x(pos), cy))
    }
}
