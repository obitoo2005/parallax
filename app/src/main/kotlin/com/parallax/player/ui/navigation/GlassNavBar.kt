package com.parallax.player.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
import com.parallax.player.ui.theme.glassSurface

/** The bottom bar: a floating frosted bar with the five main places; the current one sits in a pill. */
@Composable
fun GlassNavBar(current: TopDestination, onSelect: (TopDestination) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)
            .glassSurface(p, RoundedCornerShape(30.dp))
            .height(66.dp)
            .padding(horizontal = 4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopDestination.entries.forEach { top ->
            GlassNavItem(top, selected = top == current, onClick = { onSelect(top) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun GlassNavItem(top: TopDestination, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val haptics = LocalHapticFeedback.current
    val reduce = LocalReduceMotion.current
    val pill by animateFloatAsState(
        if (selected) 1f else 0f,
        if (reduce) tween(0) else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "navPill",
    )
    val iconTint by animateColorAsState(if (selected) p.onAccent else p.textPrimary, tween(if (reduce) 0 else 160), label = "navIcon")
    val labelTint by animateColorAsState(if (selected) p.textPrimary else p.textSecondary, tween(if (reduce) 0 else 160), label = "navLabel")
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .selectable(
                selected = selected,
                onClick = { if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(50.dp).height(30.dp), contentAlignment = Alignment.Center) {
            // The pill grows out from the icon.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { scaleX = 0.55f + 0.45f * pill; scaleY = 0.75f + 0.25f * pill; alpha = pill }
                    .clip(RoundedCornerShape(15.dp))
                    .background(p.accent),
            )
            Icon(
                if (selected) top.selectedIcon else top.icon,
                contentDescription = null, tint = iconTint, modifier = Modifier.size(IconSizes.Medium),
            )
        }
        Text(
            stringResource(top.label),
            style = MaterialTheme.typography.labelSmall,
            color = labelTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
