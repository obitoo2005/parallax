package com.parallax.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun MiniPlayer(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val fraction = if (state.hasDuration) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(p.surfaceRaised)
            .drawBehind {
                val h = 2.dp.toPx()
                drawRect(p.accent, Offset(0f, size.height - h), Size(size.width * fraction, h))
            }
            .clickable(onClick = onOpen)
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).fillMaxHeight()) {
            state.uri?.let { VideoThumbnail(it, state.positionMs, Modifier.fillMaxHeight().fillMaxWidth()) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(state.title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${Formatters.duration(state.positionMs)} / ${Formatters.duration(if (state.hasDuration) state.durationMs else null)}",
                style = HudNumerals, color = p.textSecondary,
            )
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                tint = p.textPrimary,
            )
        }
        if (state.hasNext) {
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = p.textPrimary)
            }
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_stop_playback), tint = p.textSecondary)
        }
    }
}
