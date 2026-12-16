package com.parallax.player.ui.library

import com.parallax.player.ui.components.GenomeStrip
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.core.timeline.ReplayHeat
import com.parallax.core.timeline.WatchRanges
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.GhostTimeline
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.components.posterFrameMs
import com.parallax.player.ui.theme.LocalPalette
import java.text.DateFormat
import java.util.Date

@Composable
fun DetailsScreen(
    videoId: Long,
    onBack: () -> Unit,
    onPlay: (LibraryVideo) -> Unit,
    onOpenLens: (Long) -> Unit,
    onCompare: (Long) -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    LaunchedEffect(videoId) { viewModel.load(videoId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.details_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
        }
        when (val s = state) {
            DetailsUiState.Loading -> LoadingState()
            DetailsUiState.Missing -> MessageState(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.details_missing_title),
                body = stringResource(R.string.details_missing_body),
                primaryLabel = stringResource(R.string.action_back),
                onPrimary = onBack,
            )
            is DetailsUiState.Ready -> DetailsContent(s, viewModel, onPlay = { onPlay(s.video) }, onHidden = onBack, onOpenLens = { onOpenLens(s.video.id) }, onCompare = { onCompare(s.video.id) })
        }
    }
}

@Composable
private fun DetailsContent(s: DetailsUiState.Ready, vm: DetailsViewModel, onPlay: () -> Unit, onHidden: () -> Unit, onOpenLens: () -> Unit, onCompare: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val v = s.video
    val f = v.facts
    val e = v.entity
    var renaming by remember { mutableStateOf(false) }
    var confirmHide by remember { mutableStateOf(false) }
    var confirmClearGhost by remember { mutableStateOf(false) }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.fillMaxWidth().widthIn(max = 900.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))) {
            VideoThumbnail(v.uri, v.posterFrameMs(), Modifier.fillMaxSize())
        }
        Text(v.title, style = MaterialTheme.typography.headlineSmall, color = p.textPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val resuming = f.positionMs > 0 && !f.completed
            Button(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, null)
                Text(
                    if (resuming) stringResource(R.string.action_resume_at, Formatters.duration(f.positionMs)) else stringResource(R.string.action_play),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            IconButton(onClick = { vm.setFavorite(!f.favorite) }) {
                Icon(
                    if (f.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    stringResource(if (f.favorite) R.string.cd_unfavorite else R.string.cd_favorite),
                    tint = if (f.favorite) p.accent else p.textPrimary,
                )
            }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.cd_rename), tint = p.textPrimary) }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = e.mimeType ?: "video/*"
                    putExtra(Intent.EXTRA_STREAM, v.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share_title)))
            }) { Icon(Icons.Rounded.Share, stringResource(R.string.cd_share), tint = p.textPrimary) }
            IconButton(onClick = { confirmHide = true }) { Icon(Icons.Rounded.VisibilityOff, stringResource(R.string.cd_hide), tint = p.textPrimary) }
        }

        // Temporal Lens and Video Genome
        OutlinedButton(onClick = onOpenLens, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Insights, null)
            Text(stringResource(R.string.lens_open), modifier = Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = onCompare, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Compare, null)
            Text(stringResource(R.string.parallel_open), modifier = Modifier.padding(start = 6.dp))
        }
        var addingToPlaylist by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { addingToPlaylist = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
            Text(stringResource(R.string.playlist_add_title), modifier = Modifier.padding(start = 6.dp))
        }
        if (addingToPlaylist) {
            com.parallax.player.ui.playlists.AddToPlaylistDialog(v.id, null, onDone = { addingToPlaylist = false })
        }
        s.genome?.let { g ->
            Column {
                Text(stringResource(R.string.genome_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                GenomeStrip(g, stringResource(R.string.cd_genome), Modifier.clip(RoundedCornerShape(6.dp)), accent = p.accent)
            }
        }

        // Ghost Timeline
        val duration = f.durationMs
        val ranges = WatchRanges.decode(v.state?.watchedRanges)
        if (duration != null && duration > 0) {
            Column {
                Text(stringResource(R.string.ghost_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                if (ranges.isEmpty()) {
                    Text(stringResource(R.string.ghost_empty), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                } else {
                    GhostTimeline(duration, ranges, ReplayHeat.decode(v.state?.replayHeat), p.accent, p.hairline)
                    Text(
                        stringResource(R.string.ghost_summary, (f.watchedFraction * 100).toInt(), WatchRanges.gaps(ranges, duration).size),
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                    )
                    TextButton(onClick = { confirmClearGhost = true }) { Text(stringResource(R.string.ghost_clear)) }
                }
            }
        }

        HorizontalDivider(color = p.hairline)
        Text(stringResource(R.string.details_file), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        val unknown = stringResource(R.string.value_unknown)
        Fact(stringResource(R.string.fact_duration), Formatters.duration(f.durationMs, unknown))
        Fact(stringResource(R.string.fact_resolution), listOfNotNull(
            if (f.displayWidth != null && f.displayHeight != null) "${f.displayWidth} × ${f.displayHeight}" else null,
            Formatters.resolutionLabel(f.displayWidth, f.displayHeight),
            Formatters.aspectRatio(f.displayWidth, f.displayHeight),
        ).joinToString(" · ").ifEmpty { unknown })
        Fact(stringResource(R.string.fact_frame_rate), Formatters.frameRate(f.frameRate, unknown))
        Fact(stringResource(R.string.fact_video_codec), Formatters.codecName(f.videoCodec) ?: unknown)
        Fact(stringResource(R.string.fact_audio), when (f.hasAudio) {
            false -> stringResource(R.string.value_no_audio)
            null -> unknown
            true -> listOfNotNull(
                Formatters.codecName(f.audioCodec),
                Formatters.channels(e.audioChannels),
                e.audioSampleRate?.let { "${it / 1000.0} kHz" },
                e.audioTrackCount?.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.audio_tracks, it, it) },
            ).joinToString(" · ").ifEmpty { unknown }
        })
        Fact(stringResource(R.string.fact_hdr), when (f.isHdr) { true -> stringResource(R.string.value_yes); false -> stringResource(R.string.value_no); null -> unknown })
        Fact(stringResource(R.string.fact_subtitles), f.subtitleTrackCount?.toString() ?: unknown)
        Fact(stringResource(R.string.fact_bitrate), Formatters.bitrate(f.bitrate, unknown))
        Fact(stringResource(R.string.fact_size), Formatters.bytes(f.sizeBytes, unknown))
        Fact(stringResource(R.string.fact_container), Formatters.containerName(e.mimeType, e.displayName) ?: unknown)
        Fact(stringResource(R.string.fact_file_name), e.displayName)
        Fact(stringResource(R.string.fact_folder), e.relativePath ?: f.folder ?: unknown)
        Fact(stringResource(R.string.fact_captured), f.dateTakenMs?.let { dateFormat.format(Date(it)) } ?: unknown)
        Fact(stringResource(R.string.fact_added), dateFormat.format(Date(f.dateAddedMs)))
        if (e.latitude != null && e.longitude != null) {
            Fact(stringResource(R.string.fact_location), "%.5f, %.5f".format(e.latitude, e.longitude))
        }
        if (f.probeFailed) {
            Text(stringResource(R.string.details_probe_failed, e.probeError ?: unknown), style = MaterialTheme.typography.bodySmall, color = p.danger)
        }

        HorizontalDivider(color = p.hairline)
        Text(stringResource(R.string.details_history), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Fact(stringResource(R.string.fact_watch_count), f.watchCount.toString())
        Fact(stringResource(R.string.fact_watch_time), Formatters.duration(v.state?.totalWatchMs ?: 0))
        Fact(stringResource(R.string.fact_last_watched), f.lastWatchedMs?.let { dateFormat.format(Date(it)) } ?: stringResource(R.string.value_never))
        v.state?.preferredSpeed?.let { speed ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Fact(stringResource(R.string.fact_remembered_speed), "${speed}×", Modifier.weight(1f))
                TextButton(onClick = vm::clearPreferredSpeed) { Text(stringResource(R.string.action_forget)) }
            }
        }
        if (s.moments.isNotEmpty()) {
            HorizontalDivider(color = p.hairline)
            Text(pluralStringResource(R.plurals.moment_count, s.moments.size, s.moments.size), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            s.moments.forEach { m ->
                Text("${Formatters.duration(m.startMs)}  ${m.title}", style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (renaming) {
        var text by remember { mutableStateOf(v.title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                Column {
                    OutlinedTextField(text, { text = it }, singleLine = true)
                    Text(stringResource(R.string.rename_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.rename(text); renaming = false }) { Text(stringResource(R.string.action_save)) } },
            dismissButton = {
                TextButton(onClick = { vm.rename(null); renaming = false }) { Text(stringResource(R.string.rename_reset)) }
            },
        )
    }
    if (confirmHide) {
        AlertDialog(
            onDismissRequest = { confirmHide = false },
            title = { Text(stringResource(R.string.hide_title)) },
            text = { Text(stringResource(R.string.hide_body)) },
            confirmButton = { TextButton(onClick = { vm.setHidden(true); confirmHide = false; onHidden() }) { Text(stringResource(R.string.action_hide)) } },
            dismissButton = { TextButton(onClick = { confirmHide = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmClearGhost) {
        AlertDialog(
            onDismissRequest = { confirmClearGhost = false },
            title = { Text(stringResource(R.string.ghost_clear_title)) },
            text = { Text(stringResource(R.string.ghost_clear_body)) },
            confirmButton = { TextButton(onClick = { vm.clearGhost(); confirmClearGhost = false }) { Text(stringResource(R.string.action_clear)) } },
            dismissButton = { TextButton(onClick = { confirmClearGhost = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, modifier = Modifier.weight(0.42f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.weight(0.58f))
    }
}
