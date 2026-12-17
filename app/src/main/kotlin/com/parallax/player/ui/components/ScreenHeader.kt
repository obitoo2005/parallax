package com.parallax.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.parallax.player.R
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion

/** Opens the command palette from any screen. */
val LocalCommandLauncher = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showSearch: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = LocalPalette.current
    val launch = LocalCommandLauncher.current
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = p.textPrimary,
                modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        }
        if (showSearch) {
            IconButton(onClick = launch) {
                Icon(Icons.Outlined.Search, stringResource(R.string.cd_command_palette), tint = p.textPrimary)
            }
        }
        actions()
    }
}

/** Visual capsule inside a full-height touch target. Works as a tab or a multi-select filter. */
@Composable
fun ChoicePill(label: String, selected: Boolean, multiple: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    val ms = if (LocalReduceMotion.current) 0 else 150
    val bg by animateColorAsState(if (selected) p.accent else Color.Transparent, tween(ms), label = "pillFill")
    val fg by animateColorAsState(if (selected) p.onAccent else p.textPrimary, tween(ms), label = "pillLabel")
    Box(
        modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(
            selected, role = if (multiple) Role.Checkbox else Role.Tab,
            onClick = { if (multiple || !selected) feedback.select(); onClick() },
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = MaterialTheme.typography.labelLarge, color = fg,
            modifier = Modifier.background(bg, CircleShape).border(1.dp, p.hairline, CircleShape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}
