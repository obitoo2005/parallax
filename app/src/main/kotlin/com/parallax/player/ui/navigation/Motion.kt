package com.parallax.player.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.parallax.player.ui.theme.LocalReduceMotion

/** Material's emphasized curves: a quick start that settles gently. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * How screens move. Switching tabs is a short cross-fade; opening a screen slides it in a short
 * way from the reading direction while it fades in; the player rises from below. Everything is
 * short (under 300 ms) so it never feels like waiting. With Reduce motion on, screens only fade.
 */
class ScreenMotion(private val reduce: Boolean, private val rtl: Boolean) {
    private val dir = if (rtl) -1 else 1

    private fun NavDestination.isTop() = TopDestination.entries.any { top -> hierarchy.any { it.hasRoute(top.route::class) } }
    private fun NavDestination.isPlayer() = hasRoute(PlayerRoute::class)

    fun enter(from: NavDestination, to: NavDestination): EnterTransition = when {
        reduce -> fadeIn(tween(120))
        from.isTop() && to.isTop() -> fadeIn(tween(200, delayMillis = 60))
        to.isPlayer() -> slideInVertically(tween(320, easing = EmphasizedDecelerate)) { it / 5 } + fadeIn(tween(220))
        else -> slideInHorizontally(tween(320, easing = EmphasizedDecelerate)) { dir * it / 10 } + fadeIn(tween(220))
    }

    fun exit(from: NavDestination, to: NavDestination): ExitTransition = when {
        reduce -> fadeOut(tween(90))
        from.isTop() && to.isTop() -> fadeOut(tween(90))
        to.isPlayer() -> fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.97f)
        else -> slideOutHorizontally(tween(200, easing = EmphasizedAccelerate)) { -dir * it / 20 } + fadeOut(tween(160))
    }

    fun popEnter(from: NavDestination, to: NavDestination): EnterTransition = when {
        reduce -> fadeIn(tween(120))
        from.isPlayer() -> fadeIn(tween(220)) + scaleIn(tween(260, easing = EmphasizedDecelerate), initialScale = 0.97f)
        else -> slideInHorizontally(tween(300, easing = EmphasizedDecelerate)) { -dir * it / 20 } + fadeIn(tween(220))
    }

    fun popExit(from: NavDestination, to: NavDestination): ExitTransition = when {
        reduce -> fadeOut(tween(90))
        from.isPlayer() -> slideOutVertically(tween(220, easing = EmphasizedAccelerate)) { it / 5 } + fadeOut(tween(180))
        else -> slideOutHorizontally(tween(200, easing = EmphasizedAccelerate)) { dir * it / 10 } + fadeOut(tween(150))
    }
}

@Composable
fun rememberScreenMotion(): ScreenMotion {
    val reduce = LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(reduce, rtl) { ScreenMotion(reduce, rtl) }
}
