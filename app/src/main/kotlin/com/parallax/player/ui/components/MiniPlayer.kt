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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.player.playback.PlaybackProgress
import kotlinx.coroutines.flow.StateFlow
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
import com.parallax.player.ui.theme.glassSurface

@Composable
fun MiniPlayer(
    stateFlow: StateFlow<PlaybackUiState>,
    progress: StateFlow<PlaybackProgress>,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val state by stateFlow.collectAsStateWithLifecycle()
    val prog by progress.collectAsStateWithLifecycle()
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .glassSurface(p, RoundedCornerShape(20.dp))
            .drawBehind {
                val h = 2.dp.toPx()
                // Read here, in drawing, so the bar moves without rebuilding the row.
                val fraction = if (state.hasDuration) (prog.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                drawRect(p.accent, Offset(0f, size.height - h), Size(size.width * fraction, h))
            }
            .clickable(onClick = onOpen)
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).fillMaxHeight()) {
            // One frame per minute of the video, so the picture isn't decoded again on every tick.
            state.uri?.let { VideoThumbnail(it, state.positionMs / 60_000 * 60_000, Modifier.fillMaxHeight().fillMaxWidth()) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(state.title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MiniTime(progress, if (state.hasDuration) state.durationMs else null)
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (state.playWhenReady && !state.isEnded) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (state.playWhenReady && !state.isEnded) R.string.cd_pause else R.string.cd_play),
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

/** The time line on its own, so only this text redraws each second. */
@Composable
private fun MiniTime(progress: StateFlow<PlaybackProgress>, durationMs: Long?) {
    val prog by progress.collectAsStateWithLifecycle()
    val secondsMs by remember(progress) {
        derivedStateOf(structuralEqualityPolicy()) { prog.positionMs.let { if (it < 0) it else it / 1_000 * 1_000 } }
    }
    val label = remember(secondsMs, durationMs) {
        "${Formatters.duration(secondsMs)} / ${Formatters.duration(durationMs)}"
    }
    Text(
        label,
        style = HudNumerals, color = LocalPalette.current.textSecondary,
    )
}
