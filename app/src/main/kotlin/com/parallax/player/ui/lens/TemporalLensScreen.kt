package com.parallax.player.ui.lens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.analysis.LevelPoint
import com.parallax.core.analysis.TimeSpan
import com.parallax.core.format.Formatters
import com.parallax.core.timeline.ReplayHeat
import com.parallax.core.timeline.WatchRanges
import com.parallax.player.R
import com.parallax.player.analysis.AnalysisState
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.GenomeStrip
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun TemporalLensScreen(
    videoId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    viewModel: LensViewModel = hiltViewModel(),
) {
    LaunchedEffect(videoId) { viewModel.load(videoId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.lens_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
        }
        when (val s = state) {
            LensUiState.Loading -> LoadingState()
            LensUiState.Missing -> MessageState(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.details_missing_title),
                body = stringResource(R.string.details_missing_body),
                primaryLabel = stringResource(R.string.action_back),
                onPrimary = onBack,
            )
            is LensUiState.Ready -> LensContent(s, viewModel, onOpenPlayer, onOpenDetails)
        }
    }
}

@Composable
private fun LensContent(s: LensUiState.Ready, vm: LensViewModel, onOpenPlayer: () -> Unit, onOpenDetails: (Long) -> Unit) {
    val p = LocalPalette.current
    val v = s.video
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(v.title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
        when (val a = s.analysis) {
            AnalysisState.None -> AnalysisPrompt(
                title = stringResource(R.string.lens_not_analyzed_title),
                body = stringResource(R.string.lens_not_analyzed_body),
                action = stringResource(R.string.lens_analyze),
                onAction = vm::analyze,
            )
            is AnalysisState.Queued -> Progress(stringResource(R.string.lens_queued, a.position), null, vm::cancel)
            is AnalysisState.Running -> Progress(stringResource(R.string.lens_running, (a.progress * 100).toInt()), a.progress, null)
            is AnalysisState.Failed -> AnalysisPrompt(
                title = stringResource(R.string.lens_failed_title),
                body = stringResource(R.string.lens_failed_body, a.message.ifBlank { stringResource(R.string.value_unknown) }),
                action = stringResource(R.string.action_retry),
                onAction = vm::analyze,
            )
            is AnalysisState.Ready -> {
                if (a.stale) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.lens_stale), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::analyze) { Text(stringResource(R.string.lens_reanalyze)) }
                    }
                }
                val layers = s.layers
                if (layers != null) {
                    a.genome?.let { g ->
                        Text(stringResource(R.string.genome_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                        GenomeStrip(g, stringResource(R.string.cd_genome), Modifier.clip(RoundedCornerShape(6.dp)), accent = p.accent)
                        Text(stringResource(R.string.genome_caption), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    Timeline(v, layers, s, vm, onOpenPlayer)
                    HorizontalDivider(color = p.hairline)
                    SceneDeck(v, s.deck, vm, onOpenPlayer)
                    HorizontalDivider(color = p.hairline)
                    Echoes(vm, v, onOpenPlayer)
                    HorizontalDivider(color = p.hairline)
                    Similar(vm, onOpenDetails)
                }
            }
        }
    }
}

@Composable
private fun AnalysisPrompt(title: String, body: String, action: String, onAction: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Insights, null, tint = p.accent)
        Text(title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        Button(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun Progress(label: String, fraction: Float?, onCancel: (() -> Unit)?) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
        if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.lens_running_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        if (onCancel != null) TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
    }
}

/** The layered timeline with a scrub preview. */
@Composable
private fun Timeline(v: LibraryVideo, layers: LensLayers, s: LensUiState.Ready, vm: LensViewModel, onOpenPlayer: () -> Unit) {
    val p = LocalPalette.current
    val duration = layers.durationMs.coerceAtLeast(1)
    var scrubMs by remember(v.id) { mutableLongStateOf(-1L) }
    val watched = remember(v.state?.watchedRanges) { WatchRanges.decode(v.state?.watchedRanges) }
    val heat = remember(v.state?.replayHeat) { ReplayHeat.decode(v.state?.replayHeat) }
    val hidden = s.deck.filter { it.hidden }.map { TimeSpan(it.scene.startMs, it.scene.endMs) }
    val rowLabels = listOf(
        R.string.lens_row_scenes, R.string.lens_row_motion, R.string.lens_row_audio,
        R.string.lens_row_brightness, R.string.lens_row_watched, R.string.lens_row_moments,
    ).map { stringResource(it) }

    val cdTimeline = stringResource(R.string.cd_lens_timeline)
    Text(stringResource(R.string.lens_timeline), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Row {
        Column(Modifier.width(76.dp)) {
            rowLabels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, modifier = Modifier.height(26.dp)) }
        }
        val accent = p.accent
        val track = p.hairline
        val text = p.textPrimary
        val danger = p.danger
        val momentColors = s.moments.map { it.startMs to Color(it.color) }
        Canvas(
            Modifier.weight(1f).height((26 * rowLabels.size).dp)
                .semantics { contentDescription = cdTimeline }
                .pointerInput(duration) {
                    detectTapGestures { o -> scrubMs = (o.x / size.width * duration).toLong().coerceIn(0, duration) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures { change, _ ->
                        scrubMs = (change.position.x / size.width * duration).toLong().coerceIn(0, duration)
                    }
                },
        ) {
            val rowH = size.height / rowLabels.size
            fun x(ms: Long) = size.width * (ms.toFloat() / duration).coerceIn(0f, 1f)
            // Scenes: alternating bands; hidden scenes struck through.
            layers.scenes.forEachIndexed { i, sc ->
                val color = if (i % 2 == 0) accent.copy(alpha = 0.55f) else accent.copy(alpha = 0.28f)
                drawRect(color, Offset(x(sc.startMs), 2f), Size((x(sc.endMs) - x(sc.startMs)).coerceAtLeast(1f), rowH - 4f))
            }
            hidden.forEach { h -> drawRect(danger.copy(alpha = 0.45f), Offset(x(h.startMs), rowH / 2 - 1f), Size(x(h.endMs) - x(h.startMs), 2.dp.toPx())) }
            levelArea(layers.motion, duration, rowH * 1, rowH, accent)
            layers.silences.forEach { sp -> drawRect(track, Offset(x(sp.startMs), rowH * 2), Size(x(sp.endMs) - x(sp.startMs), rowH)) }
            if (layers.audio.isNotEmpty()) levelArea(layers.audio, duration, rowH * 2, rowH, text.copy(alpha = 0.8f))
            levelLine(layers.brightness, duration, rowH * 3, rowH, text.copy(alpha = 0.8f))
            // Watched and replays.
            drawRect(track, Offset(0f, rowH * 4 + rowH / 2 - 2f), Size(size.width, 4f))
            watched.forEach { r -> drawRect(accent, Offset(x(r.startMs), rowH * 4 + rowH / 2 - 3f), Size(x(r.endMs) - x(r.startMs), 6f)) }
            if (heat.isNotEmpty() && heat.max() > 1) {
                val w = size.width / heat.size; val max = heat.max()
                heat.forEachIndexed { i, h -> if (h > 1) drawRect(accent.copy(alpha = 0.5f), Offset(i * w, rowH * 4 + 2f), Size(w * 0.8f, (rowH / 2 - 4f) * h / max)) }
            }
            momentColors.forEach { (ms, c) -> drawCircle(c, 4.dp.toPx(), Offset(x(ms), rowH * 5 + rowH / 2)) }
            if (scrubMs >= 0) drawLine(text, Offset(x(scrubMs), 0f), Offset(x(scrubMs), size.height), 2.dp.toPx())
        }
    }
    if (layers.audio.isEmpty()) Text(stringResource(R.string.lens_no_audio), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    Text(
        pluralStringResource(R.plurals.lens_summary, layers.scenes.size, layers.scenes.size, layers.silences.size),
        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
    )
    if (scrubMs < 0) {
        Text(stringResource(R.string.lens_scrub_hint), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(160.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
                VideoThumbnail(v.uri, scrubMs, Modifier.fillMaxSize())
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Formatters.duration(scrubMs), style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
                Button(onClick = { vm.playFrom(v, scrubMs); onOpenPlayer() }) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Text(stringResource(R.string.lens_play_from_here), Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

private fun DrawScope.levelArea(points: List<LevelPoint>, duration: Long, top: Float, h: Float, color: Color) {
    if (points.isEmpty()) return
    val path = Path()
    path.moveTo(0f, top + h)
    points.forEach { pt -> path.lineTo(size.width * pt.timeMs / duration, top + h - (h - 2f) * pt.level.coerceIn(0f, 1f)) }
    path.lineTo(size.width * points.last().timeMs / duration, top + h)
    path.close()
    drawPath(path, color.copy(alpha = 0.55f))
}

private fun DrawScope.levelLine(points: List<LevelPoint>, duration: Long, top: Float, h: Float, color: Color) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { i, pt ->
        val x = size.width * pt.timeMs / duration
        val y = top + h - (h - 2f) * pt.level.coerceIn(0f, 1f)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, color, style = Stroke(1.5f))
}

@Composable
private fun SceneDeck(v: LibraryVideo, deck: List<DeckScene>, vm: LensViewModel, onOpenPlayer: () -> Unit) {
    val p = LocalPalette.current
    var tagging by remember { mutableStateOf<DeckScene?>(null) }
    val hiddenCount = deck.count { it.hidden }
    Text(stringResource(R.string.deck_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Text(
        pluralStringResource(R.plurals.deck_summary, deck.size, deck.size, hiddenCount),
        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
    )
    Text(stringResource(R.string.deck_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.playDeck(v, deck); onOpenPlayer() }, enabled = deck.any { !it.hidden }) {
            Icon(Icons.Rounded.PlayArrow, null)
            Text(stringResource(R.string.deck_play), Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = vm::resetDeck) { Text(stringResource(R.string.deck_reset)) }
    }
    var addingToPlaylist by remember { mutableStateOf(false) }
    TextButton(onClick = { addingToPlaylist = true }, enabled = deck.any { !it.hidden }) {
        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
        Text(stringResource(R.string.deck_add_to_playlist), Modifier.padding(start = 6.dp))
    }
    if (addingToPlaylist) {
        com.parallax.player.ui.playlists.AddToPlaylistDialog(
            videoId = v.id,
            ranges = deck.filter { !it.hidden }.map { it.scene.startMs to it.scene.endMs },
            onDone = { addingToPlaylist = false },
        )
    }
    deck.forEachIndexed { i, d ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                .clickable { vm.playDeck(v, deck, i); onOpenPlayer() }
                .padding(8.dp)
                .alpha(if (d.hidden) 0.45f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
                VideoThumbnail(v.uri, d.scene.keyFrameMs, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.deck_scene, d.scene.index + 1, Formatters.duration(d.scene.startMs), Formatters.duration(d.scene.endMs)),
                    style = MaterialTheme.typography.bodyMedium, color = p.textPrimary,
                )
                if (d.tag.isNotBlank()) Text(d.tag, style = MaterialTheme.typography.bodySmall, color = p.accent)
                if (d.hidden) Text(stringResource(R.string.deck_hidden), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            }
            IconButton(onClick = { vm.move(deck, i, i - 1) }, enabled = i > 0, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.cd_move_up), tint = p.textPrimary)
            }
            IconButton(onClick = { vm.move(deck, i, i + 1) }, enabled = i < deck.lastIndex, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.cd_move_down), tint = p.textPrimary)
            }
            IconButton(onClick = { tagging = d }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Label, stringResource(R.string.cd_tag_scene), tint = p.textPrimary)
            }
            IconButton(onClick = { vm.toggleHidden(deck, d) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (d.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    stringResource(if (d.hidden) R.string.cd_show_scene else R.string.cd_hide_scene), tint = p.textPrimary,
                )
            }
        }
    }
    tagging?.let { d ->
        var text by remember(d) { mutableStateOf(d.tag) }
        AlertDialog(
            onDismissRequest = { tagging = null },
            title = { Text(stringResource(R.string.deck_tag_title)) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text(stringResource(R.string.deck_tag_hint)) }) },
            confirmButton = { TextButton(onClick = { vm.setTag(deck, d, text); tagging = null }) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { tagging = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Echoes(vm: LensViewModel, v: LibraryVideo, onOpenPlayer: () -> Unit) {
    val p = LocalPalette.current
    val echoes by vm.echoes.collectAsStateWithLifecycle()
    Text(stringResource(R.string.echo_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Text(stringResource(R.string.echo_body), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    val list = echoes
    if (list == null) {
        OutlinedButton(onClick = vm::findEchoes) { Text(stringResource(R.string.echo_find)) }
    } else if (list.isEmpty()) {
        Text(stringResource(R.string.echo_none), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
    } else {
        list.take(12).forEach { (m, other) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                    .clickable(enabled = other != null) { if (other != null) { vm.playFrom(other, m.otherTimeMs); onOpenPlayer() } }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.width(80.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))) { VideoThumbnail(v.uri, m.timeMs, Modifier.fillMaxSize()) }
                if (other != null) {
                    Box(Modifier.width(80.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))) { VideoThumbnail(other.uri, m.otherTimeMs, Modifier.fillMaxSize()) }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.echo_row, Formatters.duration(m.timeMs), other?.title ?: stringResource(R.string.value_unknown), Formatters.duration(m.otherTimeMs)),
                        style = MaterialTheme.typography.bodySmall, color = p.textPrimary,
                    )
                    Text(stringResource(R.string.echo_similarity, (m.similarity * 100).toInt()), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Similar(vm: LensViewModel, onOpenDetails: (Long) -> Unit) {
    val p = LocalPalette.current
    val similar by vm.similar.collectAsStateWithLifecycle()
    Text(stringResource(R.string.similar_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Text(stringResource(R.string.similar_body), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    val list = similar
    if (list == null) {
        OutlinedButton(onClick = vm::findSimilar) { Text(stringResource(R.string.similar_find)) }
    } else if (list.isEmpty()) {
        Text(stringResource(R.string.similar_none), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
    } else {
        list.forEach { (other, score) ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenDetails(other.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) { VideoThumbnail(other.uri, null, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f)) {
                    Text(other.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 2)
                    Text(stringResource(R.string.similar_score, (score * 100).toInt()), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}
