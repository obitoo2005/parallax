package com.parallax.player.ui.lens

import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.parallax.core.format.Formatters
import com.parallax.core.vision.FocusPath
import com.parallax.core.vision.FocusPoint
import com.parallax.player.R
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.roundToInt

private val Amber = Color(0xFFFFB224)

/** Focus Lens: box a subject, follow it with real tracking, check weak spots, preview the zoomed result. */
@Composable
fun FocusLensScreen(
    uri: Uri,
    positionMs: Long,
    onBack: () -> Unit,
    viewModel: FocusLensViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(uri) { viewModel.open(uri, positionMs) }
    val s by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.focus_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
                if (s.frame != null) Text(Formatters.precise(s.frameMs), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            }
            if (s.phase == LensPhase.LOADING && s.frame != null) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(20.dp), strokeWidth = 2.dp, color = p.accent)
            }
        }
        when {
            s.phase == LensPhase.FAILED -> MessageState(
                icon = Icons.Rounded.VideocamOff,
                title = stringResource(R.string.focus_failed_title),
                body = s.error?.takeIf { it.isNotBlank() } ?: stringResource(R.string.focus_failed_body),
                primaryLabel = stringResource(R.string.action_retry),
                onPrimary = viewModel::retry,
                secondaryLabel = stringResource(R.string.action_back),
                onSecondary = onBack,
            )
            s.frame == null -> LoadingState(label = stringResource(R.string.focus_loading))
            else -> Workspace(s, viewModel)
        }
    }
}

@Composable
private fun Workspace(s: LensState, vm: FocusLensViewModel) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (s.phase == LensPhase.DONE && s.points.size > 1) {
            PreviewPane(vm.player, s)
        } else {
            FramePane(s, editable = s.phase == LensPhase.SELECT || s.phase == LensPhase.CHECK, onBox = vm::setBox)
        }

        val error = s.error
        if (error != null && s.phase != LensPhase.FAILED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.focus_stopped_error, error.ifBlank { stringResource(R.string.focus_failed_body) }),
                    style = MaterialTheme.typography.bodySmall, color = p.danger, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = vm::dismissError) { Text(stringResource(R.string.action_close)) }
            }
        }

        when (s.phase) {
            LensPhase.SELECT -> SelectControls(s, vm)
            LensPhase.TRACKING -> {
                val total = (s.endMs - s.startMs).coerceAtLeast(1)
                Text(
                    stringResource(R.string.focus_tracking, Formatters.precise(s.frameMs), Formatters.precise(s.endMs)),
                    style = MaterialTheme.typography.bodyMedium, color = p.textPrimary,
                )
                LinearProgressIndicator(
                    progress = { ((s.frameMs - s.startMs).toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(), color = p.accent,
                )
                s.confidence?.let { ConfidenceLine(it) }
                CropPreview(s)
                OutlinedButton(onClick = vm::stop) { Text(stringResource(R.string.focus_stop)) }
            }
            LensPhase.CHECK -> {
                Text(
                    if (s.reviewing) stringResource(R.string.focus_review_body)
                    else stringResource(R.string.focus_check_body, ((s.confidence ?: 0f) * 100).roundToInt().coerceAtLeast(0)),
                    style = MaterialTheme.typography.bodyMedium, color = p.textPrimary,
                )
                CropPreview(s)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::confirmAndContinue) { Text(stringResource(R.string.focus_continue)) }
                    OutlinedButton(onClick = vm::finishHere) { Text(stringResource(R.string.focus_end_here)) }
                }
            }
            LensPhase.DONE -> DoneControls(s, vm)
            LensPhase.LOADING, LensPhase.FAILED -> Unit
        }

        if (s.points.size > 1) {
            Text(stringResource(R.string.focus_confidence_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            ConfidenceStrip(s, onPick = if (s.phase == LensPhase.DONE) vm::review else null)
        }
        Text(stringResource(R.string.focus_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SelectControls(s: LensState, vm: FocusLensViewModel) {
    val p = LocalPalette.current
    Text(stringResource(R.string.focus_select_body), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
    CropPreview(s)
    Text(stringResource(R.string.focus_span_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusLensViewModel.SPANS.forEach { span ->
            FilterChip(
                selected = s.spanMs == span,
                onClick = { vm.setSpan(span) },
                label = {
                    Text(
                        if (span >= Long.MAX_VALUE / 8) stringResource(R.string.focus_span_rest)
                        else stringResource(R.string.focus_span_seconds, (span / 1000).toInt()),
                    )
                },
            )
        }
    }
    Text(stringResource(R.string.focus_step_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            100L to R.string.focus_step_fine,
            250L to R.string.focus_step_normal,
            500L to R.string.focus_step_fast,
        ).forEach { (step, label) ->
            FilterChip(selected = s.stepMs == step, onClick = { vm.setStep(step) }, label = { Text(stringResource(label, step.toInt())) })
        }
    }
    Button(onClick = vm::start) { Text(stringResource(R.string.focus_start)) }
}

@Composable
private fun DoneControls(s: LensState, vm: FocusLensViewModel) {
    val p = LocalPalette.current
    val low = FocusPath.lowConfidence(s.points)
    val span = s.points.last().timeMs - s.points.first().timeMs
    Text(
        if (low.isEmpty()) stringResource(R.string.focus_done_clean, Formatters.precise(span))
        else stringResource(R.string.focus_done_low, Formatters.precise(span), low.size),
        style = MaterialTheme.typography.bodyMedium, color = p.textPrimary,
    )
    if (low.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            low.take(12).forEach { pt ->
                FilterChip(selected = false, onClick = { vm.review(pt) }, label = { Text(stringResource(R.string.focus_fix_at, Formatters.precise(pt.timeMs))) })
            }
        }
    }
    OutlinedButton(onClick = vm::restart) { Text(stringResource(R.string.focus_restart)) }
}

@Composable
private fun ConfidenceLine(confidence: Float) {
    val p = LocalPalette.current
    val low = confidence < FocusPath.LOW_CONFIDENCE
    Text(
        stringResource(R.string.focus_confidence_now, (confidence * 100).roundToInt().coerceAtLeast(0)),
        style = MaterialTheme.typography.bodySmall, color = if (low) Amber else p.textSecondary,
    )
}

/** The frame with the box; when [editable], drag to draw a box, drag inside to move it, drag its corner to resize. */
@Composable
private fun FramePane(s: LensState, editable: Boolean, onBox: (LensBox) -> Unit) {
    val p = LocalPalette.current
    val image = remember(s.frame) { s.frame?.asImageBitmap() }
    val box by rememberUpdatedState(s.box)
    val setBox by rememberUpdatedState(onBox)
    val low = (s.confidence ?: 1f) < FocusPath.LOW_CONFIDENCE
    val handle = with(LocalDensity.current) { 32.dp.toPx() }
    val stroke = with(LocalDensity.current) { 2.dp.toPx() }
    val description = stringResource(R.string.cd_focus_frame)
    val actions = listOf(
        R.string.focus_action_left to { b: LensBox -> b.shift(-0.02f, 0f) },
        R.string.focus_action_right to { b: LensBox -> b.shift(0.02f, 0f) },
        R.string.focus_action_up to { b: LensBox -> b.shift(0f, -0.02f) },
        R.string.focus_action_down to { b: LensBox -> b.shift(0f, 0.02f) },
        R.string.focus_action_bigger to { b: LensBox -> b.grow(0.02f) },
        R.string.focus_action_smaller to { b: LensBox -> b.grow(-0.02f) },
    ).map { (label, change) -> CustomAccessibilityAction(stringResource(label)) { setBox(change(box)); true } }

    Box(Modifier.fillMaxWidth().aspectRatio(s.aspect).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        val input = if (!editable) Modifier else Modifier
            .semantics { contentDescription = description; customActions = actions }
            .pointerInput(Unit) {
                var mode = 0
                var anchor = Offset.Zero
                var startBox = box
                detectDragGestures(
                    onDragStart = { o ->
                        val b = box
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val corner = Offset(b.right * w, b.bottom * h)
                        mode = when {
                            (o - corner).getDistance() < handle -> RESIZE
                            o.x / w in b.left..b.right && o.y / h in b.top..b.bottom -> MOVE
                            else -> DRAW
                        }
                        anchor = o
                        startBox = b
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat(); val h = size.height.toFloat()
                        val pos = change.position
                        val dx = (pos.x - anchor.x) / w; val dy = (pos.y - anchor.y) / h
                        setBox(
                            when (mode) {
                                MOVE -> startBox.shift(dx, dy)
                                RESIZE -> LensBox(startBox.left, startBox.top, startBox.right + dx, startBox.bottom + dy)
                                else -> {
                                    val ax = anchor.x / w; val ay = anchor.y / h
                                    val px = (pos.x / w).coerceIn(0f, 1f); val py = (pos.y / h).coerceIn(0f, 1f)
                                    LensBox(minOf(ax, px), minOf(ay, py), maxOf(ax, px), maxOf(ay, py))
                                }
                            },
                        )
                    },
                )
            }
        Canvas(Modifier.fillMaxSize().then(input)) {
            val b = box
            val color = if (low) Amber else p.accent
            drawBox(b, color, stroke, dimOutside = true)
            if (editable) drawCircle(color, radius = handle / 3, center = Offset(b.right * size.width, b.bottom * size.height))
        }
    }
}

private const val DRAW = 0
private const val MOVE = 1
private const val RESIZE = 2

private fun LensBox.shift(dx: Float, dy: Float) = LensBox(left + dx, top + dy, right + dx, bottom + dy)
private fun LensBox.grow(d: Float) = LensBox(left - d, top - d, right + d, bottom + d)

private fun DrawScope.drawBox(b: LensBox, color: Color, stroke: Float, dimOutside: Boolean) {
    val l = b.left * size.width; val t = b.top * size.height
    val r = b.right * size.width; val bt = b.bottom * size.height
    if (dimOutside) {
        val shade = Color.Black.copy(alpha = 0.45f)
        drawRect(shade, Offset.Zero, Size(size.width, t))
        drawRect(shade, Offset(0f, bt), Size(size.width, size.height - bt))
        drawRect(shade, Offset(0f, t), Size(l, bt - t))
        drawRect(shade, Offset(r, t), Size(size.width - r, bt - t))
    }
    drawRect(color, Offset(l, t), Size(r - l, bt - t), style = Stroke(stroke))
}

/** What the zoomed view would show for the current box, made from the frame on screen. */
@Composable
private fun CropPreview(s: LensState) {
    val p = LocalPalette.current
    val image = remember(s.frame) { s.frame?.asImageBitmap() } ?: return
    val b = s.box
    val point = FocusPoint(s.frameMs, (b.left + b.right) / 2, (b.top + b.bottom) / 2, b.width, b.height, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.focus_crop_preview), style = MaterialTheme.typography.labelMedium, color = p.textSecondary)
        Box(Modifier.fillMaxWidth(0.5f).aspectRatio(s.aspect).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
            Image(
                image, stringResource(R.string.cd_focus_crop),
                Modifier.fillMaxSize().graphicsLayer {
                    val v = FocusPath.view(point, size.width, size.height)
                    scaleX = v.zoom; scaleY = v.zoom; translationX = v.translateX; translationY = v.translateY
                },
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}

/** Plays the original video with the view zoomed onto the tracked path, or with the box drawn over it. */
@Composable
private fun PreviewPane(player: ExoPlayer, s: LensState) {
    val p = LocalPalette.current
    val points = s.points
    val first = points.first().timeMs
    val last = points.last().timeMs
    var cropped by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(first) }
    val holder = remember { arrayOfNulls<TextureView>(1) }
    val matrix = remember { Matrix() }
    val stroke = with(LocalDensity.current) { 2.dp.toPx() }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        player.addListener(listener)
        player.seekTo(first)
        onDispose {
            player.removeListener(listener)
            player.pause()
            holder[0]?.let { player.clearVideoTextureView(it) }
        }
    }
    LaunchedEffect(points, cropped) {
        while (true) {
            withFrameNanos { }
            var pos = player.currentPosition
            if (pos > last + 50 || pos < first - 50) {
                if (player.isPlaying || pos < first - 50) player.seekTo(first)
                pos = first
            }
            position = pos
            val view = holder[0] ?: continue
            if (view.width == 0) continue
            matrix.reset()
            val pt = FocusPath.at(points, pos.coerceIn(first, last))
            if (cropped && pt != null) {
                val v = FocusPath.view(pt, view.width.toFloat(), view.height.toFloat())
                matrix.postScale(v.zoom, v.zoom, view.width / 2f, view.height / 2f)
                matrix.postTranslate(v.translateX, v.translateY)
            }
            view.setTransform(matrix)
        }
    }

    Box(Modifier.fillMaxWidth().aspectRatio(s.aspect).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { holder[0] = it; player.setVideoTextureView(it) } },
            modifier = Modifier.fillMaxSize(),
        )
        if (!cropped) {
            Canvas(Modifier.fillMaxSize()) {
                FocusPath.at(points, position.coerceIn(first, last))?.let { drawBox(LensBox.of(it), p.accent, stroke, dimOutside = false) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = {
            if (player.isPlaying) player.pause() else {
                if (player.currentPosition >= last) player.seekTo(first)
                player.play()
            }
        }) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.cd_pause else R.string.cd_play), tint = p.textPrimary,
            )
        }
        Text(
            stringResource(R.string.focus_preview_time, Formatters.precise(position), Formatters.precise(last)),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.weight(1f),
        )
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = cropped, onClick = { cropped = true }, label = { Text(stringResource(R.string.focus_view_zoomed)) })
        FilterChip(selected = !cropped, onClick = { cropped = false }, label = { Text(stringResource(R.string.focus_view_whole)) })
    }
}

/** Confidence over time: one bar per tracked point, amber where it was weak, a dot where the user set the box. */
@Composable
private fun ConfidenceStrip(s: LensState, onPick: ((FocusPoint) -> Unit)?) {
    val p = LocalPalette.current
    val points = s.points
    val first = points.first().timeMs
    val span = (points.last().timeMs - first).coerceAtLeast(1)
    val pick by rememberUpdatedState(onPick)
    val tapModifier = if (onPick == null) Modifier else Modifier.pointerInput(points) {
        detectTapGestures { o ->
            val t = first + (o.x / size.width * span).toLong()
            points.minByOrNull { abs(it.timeMs - t) }?.let { pick?.invoke(it) }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(6.dp)).background(p.surfaceRaised).then(tapModifier)) {
        val barWidth = (size.width / points.size).coerceIn(1f, 6f)
        points.forEach { pt ->
            val x = (pt.timeMs - first).toFloat() / span * (size.width - barWidth)
            val c = pt.confidence.coerceIn(0f, 1f)
            val color = if (!pt.manual && pt.confidence < FocusPath.LOW_CONFIDENCE) Amber else p.accent
            drawRect(color, Offset(x, size.height * (1 - c)), Size(barWidth, size.height * c))
            if (pt.manual) drawCircle(p.textPrimary, radius = 3.dp.toPx(), center = Offset(x + barWidth / 2, 6.dp.toPx()))
        }
        val y = size.height * (1 - FocusPath.LOW_CONFIDENCE)
        drawLine(p.textSecondary.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
    if (onPick != null) Text(stringResource(R.string.focus_strip_hint), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
}
