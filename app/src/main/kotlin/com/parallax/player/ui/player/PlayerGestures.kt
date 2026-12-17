package com.parallax.player.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/** Callbacks for the player's gesture surface. Fractions are of the surface size. */
interface PlayerGestureHandler {
    fun acceptsDoubleTap(): Boolean
    fun onTap()
    fun onDoubleTap(side: Side)
    fun onLongPressStart()
    fun onLongPressEnd()
    fun onHorizontalDragStart()
    fun onHorizontalDrag(totalFraction: Float)
    fun onHorizontalDragEnd(cancelled: Boolean)
    fun onVerticalDrag(side: Side, deltaFraction: Float)
    fun onVerticalDragEnd()
    fun onZoom(zoom: Float, pan: Offset)
    fun onZoomEnd()
}

enum class Side { LEFT, CENTER, RIGHT }

private sealed interface FirstPhase {
    data object Up : FirstPhase
    data object Multi : FirstPhase
    data class Drag(val horizontal: Boolean) : FirstPhase
}

/**
 * One gesture recogniser for the whole video, so taps, double-taps, long-press boost, seek
 * scrubbing, brightness/volume swipes and pinch-zoom never fight each other.
 */
fun Modifier.playerGestures(enabled: Boolean, handler: PlayerGestureHandler): Modifier =
    if (!enabled) this else pointerInput(handler) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val width = size.width.toFloat().coerceAtLeast(1f)
            val height = size.height.toFloat().coerceAtLeast(1f)
            val slop = viewConfiguration.touchSlop
            fun sideOf(x: Float) = when {
                x < width / 3f -> Side.LEFT
                x > width * 2f / 3f -> Side.RIGHT
                else -> Side.CENTER
            }

            val phase = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                firstPhase(down.id, down.position, slop)
            }

            when (phase) {
                null -> { // Long press: temporary speed boost until release.
                    handler.onLongPressStart()
                    // Restore playback speed even if navigation or PiP cancels this pointer scope.
                    try { waitForAllUp() } finally { handler.onLongPressEnd() }
                }
                FirstPhase.Up -> {
                    // Waiting has no benefit when the gesture is disabled or the player is locked.
                    if (!handler.acceptsDoubleTap()) {
                        handler.onTap()
                        return@awaitEachGesture
                    }
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                        awaitFirstDown(requireUnconsumed = false)
                    }
                    if (second == null) {
                        handler.onTap()
                    } else {
                        handler.onDoubleTap(sideOf(second.position.x))
                        waitForAllUp()
                    }
                }
                FirstPhase.Multi -> {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (zoom != 1f || pan != Offset.Zero) handler.onZoom(zoom, pan)
                        event.changes.forEach { it.consume() }
                    }
                    handler.onZoomEnd()
                }
                is FirstPhase.Drag -> if (phase.horizontal) {
                    handler.onHorizontalDragStart()
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        if (event.changes.count { it.pressed } > 1) { cancelled = true; waitForAllUp(); break }
                        handler.onHorizontalDrag((c.position.x - down.position.x) / width)
                        c.consume()
                    }
                    handler.onHorizontalDragEnd(cancelled)
                } else {
                    val side = if (down.position.x < width / 2f) Side.LEFT else Side.RIGHT
                    var lastY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        // Up is positive: swiping up raises brightness or volume.
                        handler.onVerticalDrag(side, (lastY - c.position.y) / height)
                        lastY = c.position.y
                        c.consume()
                    }
                    handler.onVerticalDragEnd()
                }
            }
        }
    }

private suspend fun AwaitPointerEventScope.firstPhase(id: PointerId, start: Offset, slop: Float): FirstPhase {
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) return FirstPhase.Multi
        val c = event.changes.firstOrNull { it.id == id } ?: return FirstPhase.Up
        if (!c.pressed) return FirstPhase.Up
        val d = c.position - start
        if (d.getDistance() > slop) return FirstPhase.Drag(horizontal = abs(d.x) > abs(d.y))
    }
}

private suspend fun AwaitPointerEventScope.waitForAllUp() {
    while (true) {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
        if (event.changes.none { it.pressed }) return
    }
}
