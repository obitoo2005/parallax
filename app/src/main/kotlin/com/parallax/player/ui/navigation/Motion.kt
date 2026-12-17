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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.parallax.player.ui.theme.LocalReduceMotion

private val Settle = CubicBezierEasing(0.16f, 0.82f, 0.26f, 1f)
private val Depart = CubicBezierEasing(0.32f, 0f, 0.68f, 0.48f)

/**
 * Refresh primary tabs without sliding two entire grids at once. Nested pages still travel a
 * little in the reading direction, with a fixed dp offset to avoid long sweeps on tablets.
 * Leave the actual video plane in place: HDR SurfaceView is not a regular Compose layer.
 */
class ScreenMotion(private val reduce: Boolean, private val travel: Int) {
    private fun NavDestination.isTab() = TopDestination.entries.any { top ->
        hierarchy.any { it.hasRoute(top.route::class) }
    }

    fun enter(from: NavDestination, to: NavDestination) = appear(from, to, back = false)
    fun exit(from: NavDestination, to: NavDestination) = disappear(from, to, back = false)
    fun popEnter(from: NavDestination, to: NavDestination) = appear(from, to, back = true)
    fun popExit(from: NavDestination, to: NavDestination) = disappear(from, to, back = true)

    private fun appear(from: NavDestination, to: NavDestination, back: Boolean): EnterTransition {
        if (reduce) return EnterTransition.None
        if (to.hasRoute(PlayerRoute::class)) return fadeIn(tween(160))
        if (from.hasRoute(PlayerRoute::class)) {
            return fadeIn(tween(150)) + scaleIn(tween(235, easing = Settle), initialScale = 0.984f)
        }
        if (from.isTab() && to.isTab()) return fadeIn(tween(105), initialAlpha = 0.80f)
        val offset = if (back) -travel / 2 else travel
        return fadeIn(tween(160)) +
            slideInHorizontally(tween(245, easing = Settle)) { offset }
    }

    private fun disappear(from: NavDestination, to: NavDestination, back: Boolean): ExitTransition {
        if (reduce) return ExitTransition.None
        if (from.hasRoute(PlayerRoute::class)) return fadeOut(tween(135))
        if (to.hasRoute(PlayerRoute::class)) {
            return fadeOut(tween(150)) + scaleOut(tween(180, easing = Depart), targetScale = 0.984f)
        }
        if (from.isTab() && to.isTab()) return ExitTransition.None
        val offset = if (back) travel else -travel / 2
        return fadeOut(tween(140)) + slideOutHorizontally(tween(175, easing = Depart)) { offset }
    }
}

@Composable
fun rememberScreenMotion(): ScreenMotion {
    val reduce = LocalReduceMotion.current
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val travel = with(LocalDensity.current) { 28.dp.roundToPx() } * dir
    return remember(reduce, travel) { ScreenMotion(reduce, travel) }
}
