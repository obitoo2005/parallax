package com.parallax.player.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection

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
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return this
        .semantics {
            onClick(clickLabel) { click(); true }
            onLongClick(longClickLabel) { longClick(); true }
        }
        .pointerInput(enabled, rtl) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var up: PointerInputChange? = null
                val beforeLongPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    up = waitForUpOrCancellation()
                    true
                }
                if (beforeLongPress == true) {
                    // Lifted early: a tap. Null means a scroll took the gesture.
                    up?.let { it.consume(); click() }
                    return@awaitEachGesture
                }
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                down.consume()
                if (!enabled) {
                    // No duration to scrub through: behave like an ordinary long press.
                    longClick()
                    return@awaitEachGesture
                }
                fun fraction(x: Float): Float {
                    val f = (x / size.width).coerceIn(0f, 1f)
                    return if (rtl) 1f - f else f
                }
                var moved = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) { change.consume(); break }
                    if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) scrub(fraction(change.position.x))
                    change.consume()
                }
                scrub(null)
                if (!moved) longClick()
            }
        }
}
