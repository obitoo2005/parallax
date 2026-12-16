package com.parallax.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.parallax.player.R
import com.parallax.player.ui.theme.LocalPalette

/** Actions the root provides for media access, so any screen can show the same gate. */
data class AccessActions(
    val requestAccess: () -> Unit = {},
    val openFile: () -> Unit = {},
    val openAppSettings: () -> Unit = {},
    val deniedBefore: Boolean = false,
)

val LocalAccessActions = staticCompositionLocalOf { AccessActions() }

/** Shown when the app has no permission to read videos. Playing a single file still works. */
@Composable
fun NoAccessState(modifier: Modifier = Modifier) {
    val a = LocalAccessActions.current
    MessageState(
        icon = Icons.Rounded.VideoLibrary,
        title = stringResource(R.string.access_title),
        body = stringResource(if (a.deniedBefore) R.string.access_body_denied else R.string.access_body),
        primaryLabel = stringResource(if (a.deniedBefore) R.string.access_open_settings else R.string.access_allow),
        onPrimary = if (a.deniedBefore) a.openAppSettings else a.requestAccess,
        secondaryLabel = stringResource(R.string.access_open_file),
        onSecondary = a.openFile,
        modifier = modifier,
    )
}

/** Android 14+ partial access: say so, and offer to pick more. */
@Composable
fun PartialAccessBanner(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val a = LocalAccessActions.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.surfaceRaised)
            .clickable(onClick = a.requestAccess)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Info, null, tint = p.accent, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.access_partial_banner),
            style = MaterialTheme.typography.bodySmall,
            color = p.textPrimary,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}
