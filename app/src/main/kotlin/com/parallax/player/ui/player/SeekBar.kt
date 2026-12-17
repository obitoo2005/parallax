package com.parallax.player.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.parallax.core.timeline.TimeRange
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.LocalReduceMotion

/**
 * The player's seek bar with the Ghost Timeline drawn in: already-watched ranges, Moment
 * markers and the A-B loop region, all from real history.
 */
@Composable
fun SeekBar(
    positionMs: () -> Long,
    durationMs: Long,
    bufferedMs: () -> Long,
    watched: List<TimeRange>,
    markers: List<Long>,
    abStart: Long?,
    abEnd: Long?,
    onPreview: (Long) -> Unit,
    onCommit: (Long) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the Time Microscope at a position. Null where it isn't offered. */
    onLongPress: ((Long) -> Unit)? = null,
    longPressLabel: String? = null,
) {
    val longPress by rememberUpdatedState(onLongPress)
    val feedback by rememberUpdatedState(LocalFeedback.current)
    val label = stringResource(R.string.player_time_seek)
    val accent = Color.White
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf(false) }
    var dragMs by remember { mutableStateOf(0L) }
    val duration by rememberUpdatedState(durationMs)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val cancel by rememberUpdatedState(onCancel)
    val press by animateFloatAsState(
        if (dragging) 1f else 0f,
        animationSpec = tween(if (LocalReduceMotion.current) 0 else 110),
        label = "seek grip",
    )
    val enabled = durationMs > 0

    fun msAt(x: Float, width: Float): Long {
        if (duration <= 0 || width <= 0f) return 0
        val f = (x / width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
        return (f * duration).toLong()
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                if (!enabled) return@semantics
                contentDescription = label
                val at = positionMs()
                stateDescription = Formatters.duration(at)
                progressBarRangeInfo = ProgressBarRangeInfo(at.coerceIn(0, durationMs).toFloat(), 0f..durationMs.toFloat())
                setProgress { target -> commit(target.toLong().coerceIn(0, durationMs)); true }
                if (onLongPress != null) onLongClick(longPressLabel) { longPress?.invoke(positionMs()); true }
            }
            .pointerInput(enabled, rtl, onLongPress != null) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onLongPress = if (onLongPress != null) { offset -> longPress?.invoke(msAt(offset.x, size.width.toFloat())) } else null,
                    onTap = { offset -> commit(msAt(offset.x, size.width.toFloat())) },
                )
            }
            .pointerInput(enabled, rtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        dragMs = msAt(o.x, size.width.toFloat())
                        feedback.tick()
                        preview(dragMs)
                    },
                    onDragEnd = { dragging = false; commit(dragMs) },
                    onDragCancel = { dragging = false; cancel() },
                    onHorizontalDrag = { change, _ ->
                        val next = msAt(change.position.x, size.width.toFloat())
                        // Tactile detents at chapter-like intervals, not at every pointer event.
                        if (next / 30_000 != dragMs / 30_000) feedback.tick()
                        dragMs = next
                        preview(dragMs)
                        change.consume()
                    },
                )
            },
    ) {
        if (durationMs <= 0) return@Canvas
        val w = size.width
        val cy = size.height / 2
        val h = (4f + 2f * press).dp.toPx()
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
        span(0, bufferedMs(), Color.White.copy(alpha = 0.16f))
        watched.forEach { span(it.startMs, it.endMs, accent.copy(alpha = 0.32f)) }
        val pos = if (dragging) dragMs else positionMs()
        if (abStart != null) {
            span(abStart, abEnd ?: pos, Color.White.copy(alpha = 0.35f), h * 2.2f)
        }
        span(0, pos, accent)
        markers.forEach { m ->
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(x(m), cy - h - 3.dp.toPx()))
        }
        val radius = (7f + 2f * press).dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.22f), radius + 1.dp.toPx(), center = Offset(x(pos), cy))
        drawCircle(accent, radius, center = Offset(x(pos), cy))
    }
}
