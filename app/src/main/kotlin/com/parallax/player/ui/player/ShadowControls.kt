package com.parallax.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.ShadowSession
import kotlinx.coroutines.delay

/** The Shadow Room's minimal controls: play, the seek bar, the session clock and a way out. */
@Composable
internal fun ShadowControls(
    session: ShadowSession,
    state: PlaybackUiState,
    progress: kotlinx.coroutines.flow.StateFlow<com.parallax.player.playback.PlaybackProgress>,
    alpha: Float,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSettings: () -> Unit,
    onLeave: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.startedAtMs) {
        while (true) { now = System.currentTimeMillis(); delay(1_000) }
    }
    val dim = Color.White.copy(alpha = 0.8f)
    Box(Modifier.fillMaxSize().safeDrawingPadding().graphicsLayer { this.alpha = alpha.coerceIn(0.15f, 1f) }) {
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.shadow_leave), color = dim) }
            Text(
                stringResource(R.string.shadow_session_clock, Formatters.duration(now - session.startedAtMs)),
                style = MaterialTheme.typography.bodySmall, color = dim, modifier = Modifier.weight(1f),
            )
            state.sleepAtMs?.let { at ->
                Text(
                    stringResource(R.string.shadow_ends_in, Formatters.duration((at - now).coerceAtLeast(0))),
                    style = MaterialTheme.typography.bodySmall, color = dim, modifier = Modifier.padding(end = 8.dp),
                )
            }
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Tune, stringResource(R.string.shadow_settings), tint = dim) }
        }
        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
        ) {
            Icon(
                if (state.playWhenReady && !state.isEnded) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.playWhenReady && !state.isEnded) R.string.cd_pause else R.string.cd_play),
                tint = dim, modifier = Modifier.size(com.parallax.player.ui.theme.IconSizes.Hero),
            )
        }
        if (state.hasDuration) {
            val prog by progress.collectAsStateWithLifecycle()
            Slider(
                value = prog.positionMs.coerceIn(0, state.durationMs).toFloat(),
                onValueChange = { onSeek(it.toLong()) },
                valueRange = 0f..state.durationMs.coerceAtLeast(1).toFloat(),
                colors = SliderDefaults.colors(thumbColor = dim, activeTrackColor = dim, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** A note from the Shadow Room itself, such as headphones going away. Tap to dismiss. */
@Composable
internal fun ShadowNotice(session: ShadowSession, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val text = when {
        session.pausedForSpeaker -> stringResource(R.string.shadow_paused_headphones)
        session.noHeadphones -> stringResource(R.string.shadow_no_headphones)
        else -> return
    }
    Text(
        text, style = MaterialTheme.typography.bodySmall, color = Color.White,
        modifier = modifier.safeDrawingPadding().padding(top = 56.dp).clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.7f)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
