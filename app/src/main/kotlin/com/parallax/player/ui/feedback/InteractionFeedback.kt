package com.parallax.player.ui.feedback

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.HapticFeedbackConstantsCompat as Haptics
import androidx.core.view.ViewCompat
import com.parallax.core.feedback.TouchFeedback
import com.parallax.core.feedback.TouchFeedback.Cue
import com.parallax.player.ui.theme.LocalReduceMotion

val LocalFeedback = staticCompositionLocalOf { TouchFeedback({ false }, { 0L }) {} }

/** Scope both custom gestures and Compose's own long presses to the live app preference. */
@Composable
fun InteractionFeedback(haptics: Boolean, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    val enabled = rememberUpdatedState(haptics)
    val feedback = remember(view) {
        TouchFeedback({ enabled.value }, SystemClock::uptimeMillis) { cue ->
            // ViewCompat chooses API-appropriate fallbacks and respects system touch settings.
            // Do not force a vibrator pulse if the platform declines an effect.
            val effect = when (cue) {
                Cue.SELECT -> Haptics.SEGMENT_TICK
                Cue.ON -> Haptics.TOGGLE_ON
                Cue.OFF -> Haptics.TOGGLE_OFF
                Cue.HOLD -> Haptics.LONG_PRESS
                Cue.TICK -> Haptics.SEGMENT_FREQUENT_TICK
                Cue.CONFIRM -> Haptics.CONFIRM
                Cue.REJECT -> Haptics.REJECT
            }
            ViewCompat.performHapticFeedback(view, effect)
        }
    }
    val platform = LocalHapticFeedback.current
    val scoped = remember(platform, feedback) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                feedback.platform { platform.performHapticFeedback(hapticFeedbackType) }
            }
        }
    }
    // Compose tracks the animator duration scale. Also suppress optional effects that don't use
    // its animation clock (e.g. a thumbnail crossfade) when system animations are disabled.
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    CompositionLocalProvider(
        LocalFeedback provides feedback,
        LocalHapticFeedback provides scoped,
        LocalReduceMotion provides (reduceMotion || scale?.scaleFactor == 0f),
        content = content,
    )
}
