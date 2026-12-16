package com.parallax.player.ui.scope

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.West
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.core.visual.FrameScope
import com.parallax.player.R
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.theme.LocalPalette

private enum class GridMode { OFF, THIRDS, FINE }
private enum class ScopeMode { HISTOGRAM, WAVEFORM, OFF }

private val ZOOMS = listOf(2f, 4f, 8f, 16f, 32f)
private val LOUPE_SIZE = 168.dp

/** Video Microscope: one decoded frame with a loupe, colour sampling, scopes and guides. */
@Composable
fun VideoMicroscopeScreen(
    uri: Uri,
    positionMs: Long,
    frameRate: Float?,
    onBack: () -> Unit,
    viewModel: VideoMicroscopeViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(uri) { viewModel.open(uri, positionMs, frameRate) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.scope_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
                (state as? ScopeState.Ready)?.frame?.let { f ->
                    Text(Formatters.precise(f.positionMs), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                }
            }
            if ((state as? ScopeState.Ready)?.refreshing == true) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
            }
            val ready = state is ScopeState.Ready
            IconButton(onClick = { viewModel.step(-1) }, enabled = ready) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.parallel_frame_back), tint = p.textPrimary) }
            IconButton(onClick = { viewModel.step(1) }, enabled = ready) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.parallel_frame_forward), tint = p.textPrimary) }
        }
        when (val s = state) {
            ScopeState.Loading -> LoadingState(label = stringResource(R.string.scope_loading))
            is ScopeState.Failed -> MessageState(
                icon = Icons.Rounded.VideocamOff,
                title = stringResource(R.string.scope_failed_title),
                body = s.message ?: stringResource(R.string.scope_failed_body),
                primaryLabel = stringResource(R.string.action_retry),
                onPrimary = viewModel::retry,
                secondaryLabel = stringResource(R.string.action_back),
                onSecondary = onBack,
            )
            is ScopeState.Ready -> Workspace(s.frame)
        }
    }
}

@Composable
private fun Workspace(frame: ScopeFrame) {
    val p = LocalPalette.current
    val image = remember(frame) { frame.bitmap.asImageBitmap() }
    val waveform = remember(frame) { frame.waveform.asImageBitmap() }
    var px by remember { mutableIntStateOf(frame.width / 2) }
    var py by remember { mutableIntStateOf(frame.height / 2) }
    // Keep the point inside when a frame of another size arrives.
    px = px.coerceIn(0, frame.width - 1); py = py.coerceIn(0, frame.height - 1)
    var zoom by remember { mutableFloatStateOf(8f) }
    var grid by remember { mutableStateOf(GridMode.THIRDS) }
    var safe by remember { mutableStateOf(false) }
    var loupe by remember { mutableStateOf(true) }
    var scope by remember { mutableStateOf(ScopeMode.HISTOGRAM) }
    var radius by remember { mutableIntStateOf(0) }
    val sample = remember(frame, px, py, radius) { FrameScope.sample(frame.pixels, frame.width, frame.height, px, py, radius) }

    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 160.dp).fillMaxHeight45().background(Color.Black)) {
        val boxW = constraints.maxWidth.toFloat(); val boxH = constraints.maxHeight.toFloat()
        val scale = minOf(boxW / frame.width, boxH / frame.height)
        val dispW = frame.width * scale; val dispH = frame.height * scale
        val offX = (boxW - dispW) / 2f; val offY = (boxH - dispH) / 2f
        val toFrame by rememberUpdatedState { o: Offset ->
            px = ((o.x - offX) / scale).toInt().coerceIn(0, frame.width - 1)
            py = ((o.y - offY) / scale).toInt().coerceIn(0, frame.height - 1)
        }
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Low)
        val loupePx = with(LocalDensity.current) { LOUPE_SIZE.roundToPx() }
        val src = FrameScope.loupeSource(px, py, frame.width, frame.height, zoom, loupePx, loupePx)
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { toFrame(it) } }
                .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume(); toFrame(change.position) } },
        ) {
            val origin = Offset(offX, offY)
            val area = Size(dispW, dispH)
            when (grid) {
                GridMode.OFF -> Unit
                GridMode.THIRDS -> drawGrid(origin, area, 3)
                GridMode.FINE -> drawGrid(origin, area, 8)
            }
            if (safe) {
                for (f in listOf(FrameScope.ACTION_SAFE, FrameScope.TITLE_SAFE)) {
                    val r = FrameScope.safeArea(f)
                    drawRect(
                        Color(0xFFFFD54F), topLeft = Offset(offX + r.left * dispW, offY + r.top * dispH),
                        size = Size((r.right - r.left) * dispW, (r.bottom - r.top) * dispH), style = Stroke(1.5f),
                    )
                }
            }
            if (loupe) {
                drawRect(
                    Color.White, topLeft = Offset(offX + src.left * scale, offY + src.top * scale),
                    size = Size(src.width * scale, src.height * scale).let { Size(it.width.coerceAtLeast(4f), it.height.coerceAtLeast(4f)) },
                    style = Stroke(1.5f),
                )
            }
            val c = Offset(offX + (px + 0.5f) * scale, offY + (py + 0.5f) * scale)
            drawLine(Color.White, c - Offset(14f, 0f), c - Offset(4f, 0f), 2f)
            drawLine(Color.White, c + Offset(4f, 0f), c + Offset(14f, 0f), 2f)
            drawLine(Color.White, c - Offset(0f, 14f), c - Offset(0f, 4f), 2f)
            drawLine(Color.White, c + Offset(0f, 4f), c + Offset(0f, 14f), 2f)
        }
        if (loupe) {
            val onRight = px < frame.width / 2 || py > frame.height / 2
            Canvas(
                Modifier.align(if (onRight) Alignment.TopEnd else Alignment.TopStart).padding(8.dp).size(LOUPE_SIZE)
                    .clip(RoundedCornerShape(10.dp)).border(2.dp, Color.White, RoundedCornerShape(10.dp)),
            ) {
                drawImage(
                    image,
                    srcOffset = IntOffset(src.left, src.top),
                    srcSize = IntSize(src.width, src.height),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.None,
                )
                val cellW = size.width / src.width; val cellH = size.height / src.height
                if (cellW >= 6f) {
                    for (i in 1 until src.width) drawLine(Color.Black.copy(alpha = 0.35f), Offset(i * cellW, 0f), Offset(i * cellW, size.height), 1f)
                    for (j in 1 until src.height) drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, j * cellH), Offset(size.width, j * cellH), 1f)
                }
                val hx = (px - src.left - radius) * cellW; val hy = (py - src.top - radius) * cellH
                drawRect(Color.White, Offset(hx, hy), Size(cellW * (2 * radius + 1), cellH * (2 * radius + 1)), style = Stroke(2f))
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sample?.let { s -> Readout(s) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.scope_move_point), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.weight(1f))
            IconButton(onClick = { px = (px - 1).coerceAtLeast(0) }) { Icon(Icons.Rounded.West, stringResource(R.string.scope_move_left), tint = p.textPrimary) }
            IconButton(onClick = { py = (py - 1).coerceAtLeast(0) }) { Icon(Icons.Rounded.North, stringResource(R.string.scope_move_up), tint = p.textPrimary) }
            IconButton(onClick = { py = (py + 1).coerceAtMost(frame.height - 1) }) { Icon(Icons.Rounded.South, stringResource(R.string.scope_move_down), tint = p.textPrimary) }
            IconButton(onClick = { px = (px + 1).coerceAtMost(frame.width - 1) }) { Icon(Icons.Rounded.East, stringResource(R.string.scope_move_right), tint = p.textPrimary) }
        }

        ChipRow(stringResource(R.string.scope_scopes), listOf(ScopeMode.HISTOGRAM to R.string.scope_histogram, ScopeMode.WAVEFORM to R.string.scope_waveform, ScopeMode.OFF to R.string.scope_off), scope) { scope = it }
        when (scope) {
            ScopeMode.HISTOGRAM -> {
                Canvas(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black)) { drawHistogram(frame.histogram) }
                Text(
                    stringResource(R.string.scope_clipping, percent(frame.histogram.clippedHighlights), percent(frame.histogram.crushedShadows)),
                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                )
            }
            ScopeMode.WAVEFORM -> {
                Canvas(Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                    drawImage(waveform, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
                    for (level in listOf(0f, 0.5f, 1f)) {
                        val y = (size.height - 1f) * (1f - level)
                        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), 1f)
                    }
                }
                Text(stringResource(R.string.scope_waveform_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            }
            ScopeMode.OFF -> Unit
        }

        ChipRow(stringResource(R.string.scope_zoom), ZOOMS.map { it to it.toInt() }, zoom, labelOf = { stringResource(R.string.scope_zoom_value, it.toInt()) }) { zoom = it }
        ChipRow(stringResource(R.string.scope_sample), listOf(0, 1, 2).map { it to 0 }, radius, labelOf = { stringResource(R.string.scope_sample_value, 2 * it + 1, 2 * it + 1) }) { radius = it }
        ChipRow(stringResource(R.string.scope_grid), listOf(GridMode.OFF to R.string.scope_off, GridMode.THIRDS to R.string.scope_grid_thirds, GridMode.FINE to R.string.scope_grid_fine), grid) { grid = it }
        ToggleLine(stringResource(R.string.scope_loupe), loupe) { loupe = it }
        ToggleLine(stringResource(R.string.scope_safe), safe) { safe = it }

        Text(
            if (frame.sourceWidth != frame.width) stringResource(R.string.scope_size_scaled, frame.sourceWidth, frame.sourceHeight, frame.width, frame.height)
            else stringResource(R.string.scope_size, frame.width, frame.height),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        )
        Text(stringResource(R.string.scope_source_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }
}

/** The frame area takes up to 45 % of a tall screen so the tools stay in reach. */
@Composable
private fun Modifier.fillMaxHeight45(): Modifier {
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    return this.height((h * 0.45f).dp)
}

@Composable
private fun Readout(s: FrameScope.Sample) {
    val p = LocalPalette.current
    val (h, sat, v) = s.hsv
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Color(s.red, s.green, s.blue)).border(1.dp, p.textSecondary, RoundedCornerShape(8.dp)))
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(R.string.scope_readout_main, s.hex, s.red, s.green, s.blue), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
            Text(stringResource(R.string.scope_readout_more, h, sat, v, s.lumaPercent, s.x, s.y), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }
}

@Composable
private fun <T> ChipRow(label: String, options: List<Pair<T, Int>>, selected: T, labelOf: (@Composable (T) -> String)? = null, onSelect: (T) -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.width(64.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, res) ->
                val text = if (labelOf != null) labelOf(value) else stringResource(res)
                FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(text, maxLines = 1) })
            }
        }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

private fun percent(f: Float): String = "%.1f".format(java.util.Locale.ROOT, f * 100f)

private fun DrawScope.drawGrid(origin: Offset, area: Size, parts: Int) {
    val color = Color.White.copy(alpha = 0.45f)
    for (i in 1 until parts) {
        val x = origin.x + area.width * i / parts
        val y = origin.y + area.height * i / parts
        drawLine(color, Offset(x, origin.y), Offset(x, origin.y + area.height), 1f)
        drawLine(color, Offset(origin.x, y), Offset(origin.x + area.width, y), 1f)
    }
}

private fun DrawScope.drawHistogram(h: FrameScope.Histogram) {
    // Scale to the busiest level away from the two ends, so a clipped spike doesn't flatten the rest.
    var peak = 1
    for (i in 2..253) peak = maxOf(peak, h.red[i], h.green[i], h.blue[i], h.luma[i])
    fun path(bins: IntArray): Path = Path().apply {
        moveTo(0f, size.height)
        for (i in 0..255) {
            val x = size.width * i / 255f
            val y = size.height * (1f - (bins[i].toFloat() / peak).coerceAtMost(1f))
            lineTo(x, y)
        }
        lineTo(size.width, size.height); close()
    }
    drawPath(path(h.red), Color(0xFFFF5252).copy(alpha = 0.45f))
    drawPath(path(h.green), Color(0xFF69F0AE).copy(alpha = 0.45f))
    drawPath(path(h.blue), Color(0xFF448AFF).copy(alpha = 0.45f))
    drawPath(path(h.luma), Color.White.copy(alpha = 0.9f), style = Stroke(1.5f))
}
