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
 * Top-level destinations follow the order of the tabs, even on a restored stack. Nested pages
 * travel a little further. Use dp rather than screen fractions to avoid long sweeps on tablets.
 * Leave the actual video plane in place: HDR SurfaceView is not a regular Compose layer.
 */
class ScreenMotion(private val reduce: Boolean, private val travel: Int) {
    private fun NavDestination.tab() = TopDestination.entries.indexOfFirst { top ->
        hierarchy.any { it.hasRoute(top.route::class) }
    }

    private fun tabDistance(from: NavDestination, to: NavDestination): Int? {
        val start = from.tab()
        val end = to.tab()
        if (start < 0 || end < 0) return null
        return end.compareTo(start) * travel / 2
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
        val tab = tabDistance(from, to)
        val offset = tab ?: if (back) -travel / 2 else travel
        return fadeIn(tween(if (tab != null) 125 else 160)) +
            slideInHorizontally(tween(if (tab != null) 180 else 245, easing = Settle)) { offset }
    }

    private fun disappear(from: NavDestination, to: NavDestination, back: Boolean): ExitTransition {
        if (reduce) return ExitTransition.None
        if (from.hasRoute(PlayerRoute::class)) return fadeOut(tween(135))
        if (to.hasRoute(PlayerRoute::class)) {
            return fadeOut(tween(150)) + scaleOut(tween(180, easing = Depart), targetScale = 0.984f)
        }
        val tab = tabDistance(from, to)
        val offset = if (tab != null) -tab else if (back) travel else -travel / 2
        return fadeOut(tween(if (tab != null) 105 else 140)) +
            slideOutHorizontally(tween(if (tab != null) 125 else 175, easing = Depart)) { offset }
    }
}

@Composable
fun rememberScreenMotion(): ScreenMotion {
    val reduce = LocalReduceMotion.current
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val travel = with(LocalDensity.current) { 28.dp.roundToPx() } * dir
    return remember(reduce, travel) { ScreenMotion(reduce, travel) }
}
