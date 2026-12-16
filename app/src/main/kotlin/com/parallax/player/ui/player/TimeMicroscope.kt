package com.parallax.player.ui.player

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parallax.core.format.Formatters
import com.parallax.core.timeline.TimeMicroscope
import com.parallax.player.R
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.LocalPalette

/**
 * Time Microscope: a filmstrip around one point that zooms from the whole video down to single
 * frames, without leaving the player. Wide levels use nearby keyframes (fast, approximate);
 * narrow levels decode the exact frame.
 */
@Composable
fun TimeMicroscopePanel(
    uri: Uri,
    durationMs: Long,
    frameRate: Float?,
    startMs: Long,
    onJump: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val levels = remember(durationMs, frameRate) { TimeMicroscope.levels(durationMs, frameRate) }
    if (levels.isEmpty()) return
    // Open at the first level narrower than the whole video, so the strip shows the area around the touch.
    var index by remember { mutableIntStateOf(if (levels.size > 1) 1 else 0) }
    var center by remember { mutableLongStateOf(startMs) }
    var selected by remember { mutableLongStateOf(startMs) }
    val level = levels[index.coerceIn(levels.indices)]
    val cells = remember(level, center, durationMs) { TimeMicroscope.cells(level, center, durationMs) }

    Column(
        modifier.fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.88f))
            .pointerInput(Unit) { detectTapGestures { } } // keep taps away from the player's gestures
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.microscope_title), style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(
                    when {
                        level.isFrames -> stringResource(R.string.microscope_frames, Formatters.frameRate(frameRate))
                        level.spanMs >= durationMs -> stringResource(R.string.microscope_whole)
                        else -> stringResource(R.string.microscope_window, Formatters.duration(level.spanMs))
                    },
                    style = MaterialTheme.typography.bodySmall, color = p.accent,
                )
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close), tint = Color.White) }
        }
        Text(
            stringResource(
                when {
                    level.isFrames -> R.string.microscope_note_frames
                    level.exact -> R.string.microscope_note_exact
                    else -> R.string.microscope_note_approx
                },
            ),
            style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(cells, key = { it }) { t ->
                Column(
                    Modifier.width(104.dp).clip(RoundedCornerShape(6.dp)).clickable {
                        selected = t
                        center = t
                        if (index < levels.lastIndex) index++
                    },
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))
                            .border(2.dp, if (t == selected) p.accent else Color.Transparent, RoundedCornerShape(6.dp)),
                    ) {
                        VideoThumbnail(uri, t, Modifier.fillMaxSize(), exact = level.exact)
                    }
                    Text(
                        Formatters.precise(t), style = MaterialTheme.typography.labelSmall,
                        color = if (t == selected) p.accent else Color.White,
                        maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        if (frameRate == null && !level.isFrames && index == levels.lastIndex) {
            Text(stringResource(R.string.microscope_no_fps), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { center = TimeMicroscope.shift(level, center, -1, durationMs) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.cd_microscope_earlier), tint = Color.White)
            }
            IconButton(onClick = { center = TimeMicroscope.shift(level, center, 1, durationMs) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.cd_microscope_later), tint = Color.White)
            }
            TextButton(onClick = { index-- }, enabled = index > 0) { Text(stringResource(R.string.microscope_zoom_out)) }
            TextButton(onClick = { index++ }, enabled = index < levels.lastIndex) { Text(stringResource(R.string.microscope_zoom_in)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { onJump(selected) }) { Text(stringResource(R.string.microscope_jump, Formatters.precise(selected)), maxLines = 1) }
        }
    }
}
