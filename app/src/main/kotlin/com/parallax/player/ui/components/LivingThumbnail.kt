package com.parallax.player.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.LocalReduceMotion
import kotlin.math.abs

/**
 * Living Thumbnails: tap opens, hold and slide sideways to look through the video, hold without
 * sliding opens the menu when the finger lifts. A list that scrolls still takes ordinary swipes.
 * [onScrub] gets the finger's position across the thumbnail from 0 to 1, or null when it ends.
 */
@Composable
fun Modifier.livingThumbnail(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onScrub: (Float?) -> Unit,
    clickLabel: String? = null,
    longClickLabel: String? = null,
): Modifier {
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val scrub by rememberUpdatedState(onScrub)
    val feedback = LocalFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduce = LocalReduceMotion.current
    var held by remember { mutableStateOf(false) }
    // Only respond to a committed hold, not the down event at the start of every list fling.
    val zoom by animateFloatAsState(
        if (held && !reduce) 1.035f else 1f,
        animationSpec = tween(if (reduce) 0 else if (held) 110 else 185),
        label = "thumbnail preview",
    )
    return this
        .drawWithContent {
            if (zoom == 1f) drawContent()
            else scale(zoom) { this@drawWithContent.drawContent() }
        }
        .semantics {
            onClick(clickLabel) { feedback.select(); click(); true }
            onLongClick(longClickLabel) { feedback.hold(); longClick(); true }
        }
        .pointerInput(enabled, rtl, feedback) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var up: PointerInputChange? = null
                val beforeLongPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    up = waitForUpOrCancellation()
                    true
                }
                if (beforeLongPress == true) {
                    // Lifted early: a tap. Null means a scroll took the gesture.
                    up?.let { it.consume(); feedback.select(); click() }
                    return@awaitEachGesture
                }
                feedback.hold()
                down.consume()
                if (!enabled) {
                    // No duration to scrub through: behave like an ordinary long press.
                    longClick()
                    return@awaitEachGesture
                }
                fun fraction(x: Float): Float {
                    val f = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    return if (rtl) 1f - f else f
                }
                var moved = false
                var lastTick = fraction(down.position.x)
                held = true
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                        if (!change.pressed) { change.consume(); break }
                        if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (moved) {
                            val progress = fraction(change.position.x)
                            // A fresh fifth of the card, not every pixel or jitter at a boundary.
                            if (abs(progress - lastTick) >= 0.2f) {
                                feedback.tick()
                                lastTick = progress
                            }
                            scrub(progress)
                        }
                        change.consume()
                    }
                } finally {
                    held = false
                    scrub(null)
                }
                if (!moved) longClick()
            }
        }
}
