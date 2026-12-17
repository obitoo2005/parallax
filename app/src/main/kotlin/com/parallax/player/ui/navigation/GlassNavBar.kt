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
import androidx.compose.foundation.layout.heightIn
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
import com.parallax.player.ui.feedback.LocalFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion

/** The bottom bar: a neutral dock with an inverse pill around the active icon. */
@Composable
fun GlassNavBar(current: TopDestination, onSelect: (TopDestination) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 8.dp)
            .background(p.surfaceRaised.copy(alpha = 0.83f), RoundedCornerShape(30.dp))
            .heightIn(min = 62.dp)
            .padding(horizontal = 2.dp)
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
    val feedback = LocalFeedback.current
    val reduce = LocalReduceMotion.current
    val tint by animateColorAsState(if (selected) p.onAccent else p.textPrimary, tween(if (reduce) 0 else 180), label = "navTint")
    val pill by animateFloatAsState(
        if (selected) 1f else 0f,
        if (reduce) tween(0) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "navPill",
    )
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .selectable(
                selected = selected,
                onClick = { if (!selected) feedback.select(); onClick() },
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            // The selection pill grows out from the icon.
            Box(
                Modifier
                    .width(54.dp).height(32.dp)
                    .graphicsLayer { scaleX = 0.6f + 0.4f * pill; alpha = pill }
                    .clip(RoundedCornerShape(15.dp))
                    .background(p.accent),
            )
            Icon(top.icon, contentDescription = null, tint = tint, modifier = Modifier.size(IconSizes.Medium))
        }
        Text(
            stringResource(top.label),
            style = MaterialTheme.typography.labelMedium,
            color = p.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
