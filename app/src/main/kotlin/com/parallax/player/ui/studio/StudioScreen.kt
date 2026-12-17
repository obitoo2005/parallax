package com.parallax.player.ui.studio

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.ui.text.style.TextAlign
import com.parallax.player.ui.feedback.LocalFeedback
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.ScreenHeader
import com.parallax.player.ui.components.VideoRow
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun StudioScreen(viewModel: StudioViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    BackHandler(enabled = state.tool != null && state.job !is JobState.Running) {
        if (state.video != null) viewModel.clearVideo() else viewModel.openTool(null)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val tool = state.tool
        if (tool == null) {
            ScreenHeader(stringResource(R.string.nav_studio), subtitle = stringResource(R.string.lp_studio_intro))
            ToolList(onOpen = viewModel::openTool)
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (state.video != null) viewModel.clearVideo() else viewModel.openTool(null) }, enabled = state.job !is JobState.Running) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
            }
            Text(stringResource(tool.titleRes()), style = MaterialTheme.typography.titleLarge, color = LocalPalette.current.textPrimary)
        }
        val video = state.video
        if (video == null) {
            if (videos.isEmpty()) {
                MessageState(Icons.Rounded.VideoLibrary, stringResource(R.string.studio_no_videos_title), stringResource(R.string.studio_no_videos_body))
            } else {
                Text(stringResource(R.string.studio_pick_video), color = LocalPalette.current.textSecondary, modifier = Modifier.padding(horizontal = 20.dp))
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(videos, key = { it.id }) { v -> VideoRow(v, onClick = { viewModel.selectVideo(v) }, onLongClick = {}, compact = false) }
                }
            }
        } else {
            ToolEditor(tool, video, state, viewModel)
        }
    }
}

@Composable
private fun ToolList(onOpen: (StudioTool) -> Unit) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioTool.entries.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceRaised)
                    .clickable { feedback.select(); onOpen(t) }.padding(horizontal = 22.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon(), null, tint = p.textPrimary, modifier = Modifier.size(30.dp))
                Column(Modifier.padding(start = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(t.titleRes()), style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
                    Text(stringResource(t.bodyRes()), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
                }
            }
        }
        Text(stringResource(R.string.lp_studio_footer), style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun ToolEditor(tool: StudioTool, video: LibraryVideo, state: StudioUiState, vm: StudioViewModel) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val duration = video.facts.durationMs ?: 0L
    val running = state.job is JobState.Running
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().widthIn(max = 720.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))) {
            VideoThumbnail(video.uri, if (tool == StudioTool.CONTACT_SHEET) duration / 3 else state.startMs, Modifier.fillMaxSize())
        }
        Text(video.title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
        Text(Formatters.duration(duration), style = HudNumerals, color = p.textSecondary)

        if (duration <= 0) {
            Text(stringResource(R.string.studio_no_duration), color = p.danger)
            return@Column
        }

        when (tool) {
            StudioTool.TRIM, StudioTool.EXTRACT_AUDIO -> {
                var range by remember(state.startMs, state.endMs) { mutableStateOf(state.startMs.toFloat()..state.endMs.toFloat()) }
                Text(
                    stringResource(R.string.studio_range, Formatters.precise(range.start.toLong()), Formatters.precise(range.endInclusive.toLong()), Formatters.duration((range.endInclusive - range.start).toLong())),
                    style = HudNumerals, color = p.textPrimary,
                )
                RangeSlider(
                    value = range,
                    onValueChange = { range = it },
                    valueRange = 0f..duration.toFloat(),
                    enabled = !running,
                    onValueChangeFinished = { vm.setRange(range.start.toLong(), range.endInclusive.toLong()) },
                )
                if (tool == StudioTool.EXTRACT_AUDIO && video.facts.hasAudio == false) {
                    Text(stringResource(R.string.studio_no_audio), color = p.danger)
                }
            }
            StudioTool.CONTACT_SHEET -> {
                Text(stringResource(R.string.studio_grid, state.columns, state.rows, state.columns * state.rows), color = p.textPrimary)
                Slider(value = state.columns.toFloat(), onValueChange = { vm.setGrid(it.toInt(), state.rows) }, valueRange = 2f..6f, steps = 3, enabled = !running)
                Slider(value = state.rows.toFloat(), onValueChange = { vm.setGrid(state.columns, it.toInt()) }, valueRange = 2f..10f, steps = 7, enabled = !running)
            }
        }

        when (val job = state.job) {
            JobState.Idle -> Button(
                onClick = vm::run,
                enabled = !(tool == StudioTool.EXTRACT_AUDIO && video.facts.hasAudio == false) &&
                    (tool == StudioTool.CONTACT_SHEET || state.endMs - state.startMs >= 500),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.studio_export)) }
            is JobState.Running -> {
                LinearProgressIndicator(progress = { job.progress / 100f }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.studio_progress, job.progress), style = HudNumerals, color = p.textSecondary)
                OutlinedButton(onClick = vm::cancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_cancel)) }
            }
            is JobState.Done -> {
                Text(stringResource(R.string.studio_done, job.output.displayName, job.output.relativePath), color = p.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val type = when (tool) { StudioTool.TRIM -> "video/mp4"; StudioTool.EXTRACT_AUDIO -> "audio/mp4"; StudioTool.CONTACT_SHEET -> "image/jpeg" }
                        val open = Intent(Intent.ACTION_VIEW).setDataAndType(job.output.uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { ctx.startActivity(Intent.createChooser(open, null)) }
                    }) { Text(stringResource(R.string.action_open)) }
                    TextButton(onClick = vm::clearVideo) { Text(stringResource(R.string.studio_another)) }
                }
            }
            is JobState.Failed -> {
                Text(stringResource(R.string.studio_failed, job.message), color = p.danger)
                Button(onClick = vm::run) { Text(stringResource(R.string.action_retry)) }
            }
        }
    }
}

private fun StudioTool.titleRes() = when (this) {
    StudioTool.TRIM -> R.string.tool_trim
    StudioTool.EXTRACT_AUDIO -> R.string.tool_extract_audio
    StudioTool.CONTACT_SHEET -> R.string.tool_contact_sheet
}

private fun StudioTool.bodyRes() = when (this) {
    StudioTool.TRIM -> R.string.lp_trim_info
    StudioTool.EXTRACT_AUDIO -> R.string.tool_extract_audio_body
    StudioTool.CONTACT_SHEET -> R.string.lp_contact_info
}

private fun StudioTool.icon(): ImageVector = when (this) {
    StudioTool.TRIM -> Icons.Rounded.ContentCut
    StudioTool.EXTRACT_AUDIO -> Icons.Rounded.GraphicEq
    StudioTool.CONTACT_SHEET -> Icons.Outlined.GridView
}
