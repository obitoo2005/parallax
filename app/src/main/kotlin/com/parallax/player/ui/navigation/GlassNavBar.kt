package com.parallax.player.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
import com.parallax.player.ui.theme.glassSurface
import com.parallax.player.ui.theme.liquidPress
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The bottom bar: a floating liquid glass bar with the five main places. The current one sits in a
 * capsule that slides between tabs like a drop of liquid, stretching while it moves. The capsule
 * can also be dragged along the bar; letting go picks the tab under it.
 */
@Composable
fun GlassNavBar(current: TopDestination, onSelect: (TopDestination) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val tabs = TopDestination.entries
    val index = tabs.indexOf(current).coerceAtLeast(0)
    val position = remember { Animatable(index.toFloat()) }
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        if (!dragging) {
            if (reduce) position.snapTo(index.toFloat())
            else position.animateTo(index.toFloat(), spring(dampingRatio = 0.62f, stiffness = 360f))
        }
    }
    val barInteraction = remember { MutableInteractionSource() }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)
            .liquidPress(barInteraction, pressedScale = 1.02f)
            .glassSurface(p, RoundedCornerShape(33.dp), elevation = 12.dp)
            .height(66.dp)
            .padding(4.dp),
    ) {
        val itemWidth = maxWidth / tabs.size
        val itemPx = with(LocalDensity.current) { itemWidth.toPx() }
        // The capsule: one shape for the whole bar, so it can travel and stretch between tabs.
        Box(
            Modifier
                .width(itemWidth)
                .fillMaxHeight()
                .offset { IntOffset((position.value * itemPx).roundToInt(), 0) }
                .graphicsLayer {
                    position.value // redraw on every frame of the slide, not only when the velocity is read
                    val stretch = (abs(position.velocity) / 9f).coerceIn(0f, 0.45f) + if (dragging) 0.08f else 0f
                    scaleX = 1f + stretch
                    scaleY = 1f - stretch * 0.22f
                }
                .clip(RoundedCornerShape(29.dp))
                .background(p.accent),
        )
        Row(
            Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(itemPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            val target = position.value.roundToInt().coerceIn(0, tabs.lastIndex)
                            scope.launch { position.animateTo(target.toFloat(), spring(dampingRatio = 0.62f, stiffness = 360f)) }
                            if (tabs[target] != current) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(tabs[target])
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            scope.launch { position.animateTo(index.toFloat()) }
                        },
                    ) { change, dx ->
                        change.consume()
                        scope.launch { position.snapTo((position.value + dx / itemPx).coerceIn(-0.15f, tabs.lastIndex + 0.15f)) }
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, top ->
                GlassNavItem(
                    top, selected = top == current,
                    covered = { (1f - abs(position.value - i)).coerceIn(0f, 1f) },
                    onClick = { onSelect(top) },
                    pressSource = barInteraction,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun GlassNavItem(
    top: TopDestination,
    selected: Boolean,
    covered: () -> Float,
    onClick: () -> Unit,
    pressSource: MutableInteractionSource,
    modifier: Modifier,
) {
    val p = LocalPalette.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    // Mirror presses to the bar so the whole bar swells a little, as Apple's does.
    LaunchedEffect(interaction) { interaction.interactions.collect { pressSource.tryEmit(it) } }
    Column(
        modifier
            .fillMaxHeight()
            .liquidPress(interaction, pressedScale = 1.12f)
            .clip(RoundedCornerShape(29.dp))
            .selectable(
                selected = selected,
                onClick = { if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
                role = Role.Tab,
                interactionSource = interaction,
                indication = null,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Icon and label colours follow the capsule as it passes, not the tab change.
        val onCapsule = p.onAccent
        Icon(
            if (selected) top.selectedIcon else top.icon,
            contentDescription = null,
            tint = lerp(p.textPrimary, onCapsule, covered()),
            modifier = Modifier.size(IconSizes.Medium),
        )
        Text(
            stringResource(top.label),
            style = MaterialTheme.typography.labelSmall,
            color = lerp(p.textSecondary, onCapsule, covered()),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
