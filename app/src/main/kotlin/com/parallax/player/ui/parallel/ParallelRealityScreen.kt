package com.parallax.player.ui.parallel

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.ExoPlayer
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.LocalPalette

/** Parallel Reality: two local videos side by side, stacked or overlaid, kept in step. */
@Composable
fun ParallelRealityScreen(
    firstVideoId: Long?,
    onBack: () -> Unit,
    viewModel: ParallelViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(firstVideoId) { viewModel.open(firstVideoId) }
    val s by viewModel.state.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Side?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.parallel_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            if (s.first != null && s.second != null) {
                IconButton(onClick = viewModel::swap) { Icon(Icons.Rounded.SwapHoriz, stringResource(R.string.parallel_swap), tint = p.textPrimary) }
            }
        }

        if (s.first == null || s.second == null) {
            Column(Modifier.fillMaxWidth().weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.parallel_intro), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
                PickCard(stringResource(R.string.parallel_first), s.first, Modifier.weight(1f)) { picking = Side.FIRST }
                PickCard(stringResource(R.string.parallel_second), s.second, Modifier.weight(1f)) { picking = Side.SECOND }
            }
        } else {
            Workspace(s, viewModel, Modifier.fillMaxWidth().weight(1f).background(Color.Black))
            Controls(s, viewModel, onChange = { picking = it }, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp))
        }
    }

    s.error?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text(stringResource(R.string.parallel_error_title)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = viewModel::dismissError) { Text(stringResource(R.string.action_close)) } },
        )
    }
    picking?.let { side ->
        VideoPicker(
            title = stringResource(if (side == Side.FIRST) R.string.parallel_pick_first else R.string.parallel_pick_second),
            exclude = (if (side == Side.FIRST) s.second else s.first)?.id,
            viewModel = viewModel,
            onPick = { viewModel.pick(side, it); picking = null },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun PickCard(label: String, video: LibraryVideo?, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (video != null) {
            VideoThumbnail(video.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text(
                video.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(10.dp),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Compare, null, tint = p.accent, modifier = Modifier.size(32.dp))
                Text(label, style = MaterialTheme.typography.titleMedium, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun Workspace(s: ParallelState, vm: ParallelViewModel, modifier: Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val first = @Composable { m: Modifier -> Pane(Side.FIRST, s, vm, m) }
    val second = @Composable { m: Modifier -> Pane(Side.SECOND, s, vm, m) }
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        when (s.layout) {
            ParallelLayout.SIDE_BY_SIDE -> Row(Modifier.fillMaxSize()) {
                first(Modifier.weight(s.split).fillMaxHeight())
                SplitHandle(vertical = true, vm) { dx, _ -> vm.moveSplit((if (rtl) -dx else dx) / widthPx) }
                second(Modifier.weight(1f - s.split).fillMaxHeight())
            }
            ParallelLayout.STACKED -> Column(Modifier.fillMaxSize()) {
                first(Modifier.weight(s.split).fillMaxWidth())
                SplitHandle(vertical = false, vm) { _, dy -> vm.moveSplit(dy / heightPx) }
                second(Modifier.weight(1f - s.split).fillMaxWidth())
            }
            ParallelLayout.OVERLAY -> Box(Modifier.fillMaxSize()) {
                first(Modifier.fillMaxSize())
                Pane(Side.SECOND, s, vm, Modifier.fillMaxSize(), alpha = s.overlayAlpha, showLabel = false)
            }
        }
    }
}

@Composable
private fun SplitHandle(vertical: Boolean, vm: ParallelViewModel, onDrag: (Float, Float) -> Unit) {
    val p = LocalPalette.current
    val drag by rememberUpdatedState(onDrag)
    val more = stringResource(R.string.parallel_divider_first)
    val less = stringResource(R.string.parallel_divider_second)
    val label = stringResource(R.string.cd_parallel_divider)
    Box(
        (if (vertical) Modifier.width(14.dp).fillMaxHeight() else Modifier.height(14.dp).fillMaxWidth())
            .pointerInput(vertical) { detectDragGestures { change, amount -> change.consume(); drag(amount.x, amount.y) } }
            .semantics {
                contentDescription = label
                customActions = listOf(
                    CustomAccessibilityAction(more) { vm.moveSplit(0.1f); true },
                    CustomAccessibilityAction(less) { vm.moveSplit(-0.1f); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            (if (vertical) Modifier.width(3.dp).height(40.dp) else Modifier.height(3.dp).width(40.dp))
                .clip(RoundedCornerShape(2.dp)).background(p.accent),
        )
    }
}

@Composable
private fun Pane(side: Side, s: ParallelState, vm: ParallelViewModel, modifier: Modifier, alpha: Float = 1f, showLabel: Boolean = true) {
    val video = (if (side == Side.FIRST) s.first else s.second) ?: return
    val aspect = (if (side == Side.FIRST) s.firstAspect else s.secondAspect)
        ?: video.facts.let { f ->
            val w = f.width; val h = f.height
            if (w != null && h != null && w > 0 && h > 0) {
                if ((f.rotationDegrees ?: 0) % 180 != 0) h.toFloat() / w else w.toFloat() / h
            } else null
        }
        ?: (16f / 9f)
    val positionMs = if (side == Side.FIRST) s.firstMs else s.secondMs
    val selected = !s.linked && s.selected == side
    Box(
        modifier.clickable(enabled = !s.linked) { vm.select(side) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.aspectRatio(aspect)) {
            if (s.frameFallback) {
                VideoThumbnail(video.uri, positionMs, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, exact = true)
            } else {
                PlayerTexture(if (side == Side.FIRST) vm.firstPlayer else vm.secondPlayer, alpha, Modifier.fillMaxSize())
            }
        }
        if (showLabel) {
            Text(
                stringResource(if (side == Side.FIRST) R.string.parallel_label_first else R.string.parallel_label_second, Formatters.precise(positionMs)),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (selected) LocalPalette.current.accent else Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun PlayerTexture(player: ExoPlayer, alpha: Float, modifier: Modifier) {
    val holder = remember { arrayOfNulls<TextureView>(1) }
    AndroidView(
        factory = { ctx -> TextureView(ctx).also { holder[0] = it; player.setVideoTextureView(it) } },
        modifier = modifier,
        update = { tv -> tv.alpha = alpha },
    )
    DisposableEffect(player) {
        onDispose { holder[0]?.let { player.clearVideoTextureView(it) } }
    }
}

@Composable
private fun Controls(s: ParallelState, vm: ParallelViewModel, onChange: (Side) -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val moveSecond = !s.linked && s.selected == Side.SECOND
    val position = if (moveSecond) s.secondMs else s.firstMs
    val duration = (if (moveSecond) s.secondDurationMs else s.firstDurationMs).takeIf { it > 0 }
        ?: (if (moveSecond) s.second?.facts?.durationMs else s.first?.facts?.durationMs) ?: 0L
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (s.frameFallback) {
            Text(stringResource(R.string.parallel_fallback), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            TextButton(onClick = vm::retryLive) { Text(stringResource(R.string.parallel_retry_live)) }
        }
        Slider(
            value = position.coerceIn(0, duration.coerceAtLeast(1)).toFloat(),
            onValueChange = { vm.seek(it.toLong()) },
            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            enabled = duration > 0,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.parallel_times, Formatters.precise(s.firstMs), Formatters.precise(s.secondMs)),
                style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.stepFrames(-1) }) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.parallel_frame_back), tint = p.textPrimary) }
            IconButton(onClick = vm::togglePlay, enabled = !s.frameFallback) {
                Icon(
                    if (s.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (s.playing) R.string.cd_pause else R.string.cd_play), tint = p.textPrimary,
                )
            }
            IconButton(onClick = { vm.stepFrames(1) }) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.parallel_frame_forward), tint = p.textPrimary) }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.parallel_linked), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
                Text(
                    stringResource(if (s.linked) R.string.parallel_linked_on else R.string.parallel_linked_off),
                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                )
            }
            Switch(s.linked, vm::setLinked)
        }
        if (s.linked) {
            Text(
                stringResource(R.string.parallel_offset, signed(s.offsetMs)),
                style = MaterialTheme.typography.bodyMedium, color = p.textPrimary,
            )
            val frame = com.parallax.core.timeline.ParallelSync.frameMs(s.second?.facts?.frameRate)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(-1000L, -100L, -frame, frame, 100L, 1000L).forEach { d ->
                    OutlinedButton(onClick = { vm.nudgeOffset(d) }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text(nudgeLabel(d, frame), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            if (s.offsetMs != 0L) TextButton(onClick = vm::resetOffset) { Text(stringResource(R.string.parallel_offset_reset)) }
        } else {
            ChipRow(
                stringResource(R.string.parallel_controls_for),
                listOf(Side.FIRST to R.string.parallel_first_short, Side.SECOND to R.string.parallel_second_short),
                s.selected, vm::select,
            )
        }

        ChipRow(
            stringResource(R.string.parallel_layout),
            listOf(
                ParallelLayout.SIDE_BY_SIDE to R.string.parallel_layout_side,
                ParallelLayout.STACKED to R.string.parallel_layout_stacked,
                ParallelLayout.OVERLAY to R.string.parallel_layout_overlay,
            ),
            s.layout, vm::setLayout,
        )
        if (s.layout == ParallelLayout.OVERLAY) {
            Text(stringResource(R.string.parallel_overlay_strength, (s.overlayAlpha * 100).toInt()), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            Slider(s.overlayAlpha, vm::setOverlayAlpha)
        }
        ChipRow(
            stringResource(R.string.parallel_audio),
            listOf(
                ParallelAudio.FIRST to R.string.parallel_first_short,
                ParallelAudio.SECOND to R.string.parallel_second_short,
                ParallelAudio.NONE to R.string.parallel_audio_none,
            ),
            s.audio, vm::setAudio,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onChange(Side.FIRST) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.parallel_change_first), maxLines = 1) }
            OutlinedButton(onClick = { onChange(Side.SECOND) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.parallel_change_second), maxLines = 1) }
        }
    }
}

@Composable
private fun <T> ChipRow(label: String, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.width(72.dp))
        options.forEach { (value, res) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(stringResource(res), maxLines = 1) })
        }
    }
}

@Composable
private fun nudgeLabel(deltaMs: Long, frameMs: Long): String = when {
    deltaMs == -frameMs -> stringResource(R.string.parallel_nudge_frame_back)
    deltaMs == frameMs -> stringResource(R.string.parallel_nudge_frame_forward)
    else -> signed(deltaMs)
}

@Composable
private fun signed(ms: Long): String {
    val abs = kotlin.math.abs(ms)
    val number = "%d.%03d".format(java.util.Locale.ROOT, abs / 1000, abs % 1000)
    val sign = when {
        ms > 0 -> "+"
        ms < 0 -> "\u2212"
        else -> ""
    }
    return stringResource(R.string.parallel_seconds, sign + number)
}

@Composable
private fun VideoPicker(title: String, exclude: Long?, viewModel: ParallelViewModel, onPick: (LibraryVideo) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp)) {
                val list = videos
                when {
                    list == null -> LoadingState(Modifier.height(120.dp))
                    list.isEmpty() -> MessageState(
                        icon = Icons.Rounded.Compare,
                        title = stringResource(R.string.parallel_pick_empty_title),
                        body = stringResource(R.string.parallel_pick_empty_body),
                    )
                    else -> {
                        OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(stringResource(R.string.parallel_pick_search)) }, modifier = Modifier.fillMaxWidth())
                        val shown = list.filter { it.id != exclude && (query.isBlank() || it.title.contains(query.trim(), ignoreCase = true)) }
                        if (shown.isEmpty()) {
                            Text(stringResource(R.string.parallel_pick_no_match), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 12.dp))
                        }
                        LazyColumn(Modifier.padding(top = 8.dp)) {
                            items(shown, key = { it.id }) { v ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(v) }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    VideoThumbnail(v.uri, null, Modifier.width(72.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)))
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(v.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(Formatters.duration(v.facts.durationMs), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
