package com.parallax.player.ui.components

import com.parallax.player.ui.theme.AppIcons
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    video: (@Composable (Modifier) -> Unit)? = null,
) {
    val p = LocalPalette.current
    val state by stateFlow.collectAsStateWithLifecycle()
    val prog by progress.collectAsStateWithLifecycle()
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .glassSurface(p, RoundedCornerShape(22.dp), elevation = 10.dp)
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
        Box(Modifier.padding(start = 8.dp).width(72.dp).height(44.dp).clip(RoundedCornerShape(12.dp))) {
            // The playing video itself, live, cropped to fill the little frame. Before the first frame
            // arrives (and for files with no picture) a still from the file shows instead.
            state.uri?.let { VideoThumbnail(it, state.positionMs / 60_000 * 60_000, Modifier.fillMaxHeight().fillMaxWidth()) }
            if (video != null && state.uri != null) {
                val ratio = state.aspectRatio.takeIf { it > 0f } ?: (16f / 9f)
                val frame = 72f / 44f
                val size = if (ratio > frame) Modifier.requiredSize((44 * ratio).dp, 44.dp) else Modifier.requiredSize(72.dp, (72 / ratio).dp)
                video(Modifier.align(Alignment.Center).then(size))
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(state.title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MiniTime(progress, if (state.hasDuration) state.durationMs else null)
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (state.isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                contentDescription = stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                tint = p.textPrimary,
            )
        }
        if (state.hasNext) {
            IconButton(onClick = onNext) {
                Icon(AppIcons.SkipNext, contentDescription = stringResource(R.string.cd_next), tint = p.textPrimary)
            }
        }
        IconButton(onClick = onClose) {
            Icon(AppIcons.Close, contentDescription = stringResource(R.string.cd_stop_playback), tint = p.textSecondary)
        }
    }
}

/** The time line on its own, so only this text redraws each second. */
@Composable
private fun MiniTime(progress: StateFlow<PlaybackProgress>, durationMs: Long?) {
    val prog by progress.collectAsStateWithLifecycle()
    Text(
        "${Formatters.duration(prog.positionMs)} / ${Formatters.duration(durationMs)}",
        style = MaterialTheme.typography.labelMedium, color = LocalPalette.current.textSecondary,
        maxLines = 1, softWrap = false,
    )
}
