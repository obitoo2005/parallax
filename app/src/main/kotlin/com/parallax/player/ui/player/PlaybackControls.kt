package com.parallax.player.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.core.timeline.TimeRange
import com.parallax.player.R
import com.parallax.player.data.settings.ControlMode
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.PlayerController
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalReduceMotion

/** White chrome on the picture, independent of the chosen library palette. */
@Composable
internal fun Controls(
    state: PlaybackUiState,
    mode: ControlMode,
    skipSeconds: Int,
    watched: List<TimeRange>,
    momentPositions: List<Long>,
    scrubPreviewMs: Long,
    onBack: () -> Unit,
    onPanel: (PlayerPanel) -> Unit,
    onLock: () -> Unit,
    onFit: () -> Unit,
    fit: FitMode,
    onCast: (() -> Unit)?,
    onTogglePlay: () -> Unit,
    onSkip: (Long) -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekCancel: () -> Unit,
    onMicroscope: ((Long) -> Unit)?,
    showTransport: Boolean,
    controller: PlayerController,
) {
    val minimal = mode == ControlMode.MINIMAL
    val cinema = mode == ControlMode.CINEMA
    val precision = mode == ControlMode.PRECISION
    val shade = remember(cinema) {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = if (cinema) 0.42f else 0.68f),
            0.30f to Color.Transparent,
            0.63f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (cinema) 0.58f else 0.87f),
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(shade).safeDrawingPadding()) {
        val compact = maxHeight < 410.dp
        val inset = if (maxWidth < 350.dp) 10.dp else 18.dp
        Column(
            Modifier.fillMaxSize().padding(top = if (compact) 0.dp else 14.dp, bottom = if (compact) 4.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WhiteButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.cd_back), 32.dp, onBack)
                Spacer(Modifier.weight(1f))
                if (state.sleepAtMs != null || state.sleepAfterCurrent) {
                    WhiteButton(Icons.Rounded.Bedtime, stringResource(R.string.cd_sleep)) { onPanel(PlayerPanel.SLEEP) }
                }
                if (!minimal) {
                    if (onCast != null) WhiteButton(Icons.Outlined.Cast, stringResource(R.string.player_cast_settings), onClick = onCast)
                    WhiteButton(Icons.Outlined.Headphones, stringResource(R.string.cd_audio)) { onPanel(PlayerPanel.AUDIO) }
                }
                WhiteButton(Icons.Rounded.MoreHoriz, stringResource(R.string.cd_more)) { onPanel(PlayerPanel.MORE) }
            }
            // Reserve a stable area even while a gesture is displaying feedback.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (showTransport) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 30.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!minimal) SkipButton(false, skipSeconds) { onSkip(-skipSeconds * 1000L) }
                        PlayButton(state, compact, onTogglePlay)
                        if (!minimal) SkipButton(true, skipSeconds) { onSkip(skipSeconds * 1000L) }
                    }
                }
            }
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = inset),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (precision) PrecisionStrip(state, controller)
                SeekSection(
                    controller = controller,
                    scrubPreviewMs = scrubPreviewMs,
                    precision = precision,
                    durationMs = if (state.hasDuration) state.durationMs else null,
                    watched = if (cinema) emptyList() else watched,
                    markers = if (cinema) emptyList() else momentPositions,
                    abStart = state.abStartMs,
                    abEnd = state.abEndMs,
                    onSeekPreview = onSeekPreview,
                    onSeekCommit = onSeekCommit,
                    onSeekCancel = onSeekCancel,
                    onMicroscope = onMicroscope,
                )
                if (!minimal) {
                    PlaybackDock(state.speed, fit, compact, onLock, onFit, onPanel)
                }
            }
        }
    }
}

@Composable
private fun WhiteButton(icon: ImageVector, label: String, size: Dp = 24.dp, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(size))
    }
}

@Composable
private fun PlaybackDock(
    speed: Float,
    fit: FitMode,
    compact: Boolean,
    onLock: () -> Unit,
    onFit: () -> Unit,
    onPanel: (PlayerPanel) -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.widthIn(max = 440.dp).fillMaxWidth()
            .background(Color(0xC9252527), shape)
            .border(0.5.dp, Color.White.copy(alpha = 0.11f), shape)
            .padding(vertical = if (compact) 0.dp else 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WhiteButton(Icons.Outlined.Lock, stringResource(R.string.cd_lock), 21.dp, onLock)
        WhiteButton(
            if (fit == FitMode.FILL) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
            stringResource(R.string.cd_fit, stringResource(fit.labelRes())), 27.dp, onFit,
        )
        val speedName = stringResource(R.string.cd_speed)
        IconButton(onClick = { onPanel(PlayerPanel.SPEED) }, modifier = Modifier.size(48.dp)) {
            Box(
                Modifier.size(32.dp).border(1.4.dp, Color.White, CircleShape)
                    .semantics { contentDescription = "$speedName, $speed×" },
                contentAlignment = Alignment.Center,
            ) {
                // The glyph behaves like an icon; its full value is also exposed to TalkBack.
                Text(
                    "$speed×", modifier = Modifier.clearAndSetSemantics {},
                    fontSize = with(LocalDensity.current) { (if (speed.toString().length > 3) 9.dp else 10.dp).toSp() },
                    fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                )
            }
        }
        WhiteButton(Icons.Outlined.Subtitles, stringResource(R.string.cd_subtitles)) { onPanel(PlayerPanel.SUBTITLES) }
        WhiteButton(Icons.Outlined.Tune, stringResource(R.string.panel_picture)) { onPanel(PlayerPanel.PICTURE) }
    }
}

private enum class Transport { REPLAY, PAUSE, PLAY }

@Composable
private fun PlayButton(state: PlaybackUiState, compact: Boolean, onClick: () -> Unit) {
    val action = when {
        state.isEnded -> Transport.REPLAY
        state.playWhenReady -> Transport.PAUSE
        else -> Transport.PLAY
    }
    val label = stringResource(when (action) {
        Transport.REPLAY -> R.string.player_replay_video
        Transport.PAUSE -> R.string.cd_pause
        Transport.PLAY -> R.string.cd_play
    })
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (down && !reduce) 0.92f else 1f,
        animationSpec = tween(if (reduce) 0 else if (down) 45 else 105), label = "play press",
    )
    Box(
        Modifier.size(if (compact) 64.dp else 82.dp)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = ripple(color = Color.White), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // Only the visual shrinks: the touch and accessibility bounds stay the same.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .background(Color.Black.copy(alpha = 0.44f), CircleShape)
                .border(1.5.dp, Color.White.copy(alpha = 0.43f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isBuffering) {
                CircularProgressIndicator(Modifier.fillMaxSize().padding(2.dp), color = Color.White, strokeWidth = 2.dp)
            }
            // Match Media3 and the spoken label immediately, instead of overlapping both glyphs.
            Icon(
                when (action) {
                    Transport.PAUSE -> Icons.Rounded.Pause
                    Transport.PLAY -> Icons.Rounded.PlayArrow
                    Transport.REPLAY -> Icons.Rounded.Replay
                },
                contentDescription = null, tint = Color.White,
                modifier = Modifier.size(if (compact) 36.dp else 46.dp),
            )
        }
    }
}

/** The skip amount is user-configurable, so don't put a fixed "10" in the glyph. */
@Composable
private fun SkipButton(forward: Boolean, seconds: Int, onClick: () -> Unit) {
    val label = stringResource(if (forward) R.string.cd_forward else R.string.cd_rewind, seconds)
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp).semantics { contentDescription = label }) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize()
                .graphicsLayer { scaleX = if (forward) 1f else -1f }
                .drawWithCache {
                    val d = size.minDimension
                    val arrow = Path().apply {
                        moveTo(d * 0.46f, 0f)
                        lineTo(d * 0.65f, d * 0.12f)
                        lineTo(d * 0.46f, d * 0.24f)
                        close()
                    }
                    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    val start = Offset(d * 0.12f, d * 0.12f)
                    val arc = Size(d * 0.76f, d * 0.76f)
                    onDrawBehind {
                        drawArc(Color.White, -55f, 325f, false, topLeft = start, size = arc, style = stroke)
                        drawPath(arrow, Color.White)
                    }
                },
            )
            Text(
                seconds.toString(), color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.clearAndSetSemantics {},
                fontSize = with(LocalDensity.current) { (if (seconds > 99) 11.dp else 13.dp).toSp() },
                maxLines = 1,
            )
        }
    }
}

/** Isolate Media3's high-frequency updates here; the transport and dock do not recompose on every tick. */
@Composable
private fun SeekSection(
    controller: PlayerController,
    scrubPreviewMs: Long,
    precision: Boolean,
    durationMs: Long?,
    watched: List<TimeRange>,
    markers: List<Long>,
    abStart: Long?,
    abEnd: Long?,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onSeekCancel: () -> Unit,
    onMicroscope: ((Long) -> Unit)?,
) {
    val progress by controller.progress.collectAsStateWithLifecycle()
    val preview by rememberUpdatedState(scrubPreviewMs)
    val position = remember(controller) { { if (preview >= 0) preview else progress.positionMs } }
    val buffer = remember(controller) { { progress.bufferedMs } }
    val end = remember(durationMs) { Formatters.duration(durationMs) }
    val label = MaterialTheme.typography.labelLarge.copy(
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", letterSpacing = 0.sp,
    )
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val separate = precision || LocalDensity.current.fontScale > 1.35f || maxWidth < 285.dp
        Column {
            if (separate) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SeekTime(position, precision, label)
                    Text(end, style = label, color = Color.White)
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!separate) SeekTime(position, precision, label)
                SeekBar(
                    positionMs = position, durationMs = durationMs ?: 0, bufferedMs = buffer,
                    watched = watched, markers = markers, abStart = abStart, abEnd = abEnd,
                    onPreview = onSeekPreview, onCommit = onSeekCommit, onCancel = onSeekCancel,
                    modifier = Modifier.weight(1f), onLongPress = onMicroscope,
                    longPressLabel = stringResource(R.string.microscope_open),
                )
                if (!separate) Text(end, style = label, color = Color.White)
            }
        }
    }
}

@Composable
private fun SeekTime(position: () -> Long, precision: Boolean, label: androidx.compose.ui.text.TextStyle) {
    val visibleTime by remember(position, precision) {
        derivedStateOf(structuralEqualityPolicy()) {
            val ms = position()
            if (precision || ms < 0) ms else ms / 1_000 * 1_000
        }
    }
    val time = remember(visibleTime, precision) {
        if (precision) Formatters.precise(visibleTime) else Formatters.duration(visibleTime)
    }
    Text(time, style = label, color = Color.White)
}

@Composable
private fun PrecisionStrip(state: PlaybackUiState, controller: PlayerController) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PrecisionButton(stringResource(R.string.precision_frame_back)) { controller.stepFrame(false) }
        PrecisionButton(stringResource(R.string.precision_frame_forward)) { controller.stepFrame(true) }
        PrecisionButton(
            when {
                state.abStartMs == null -> stringResource(R.string.precision_set_a)
                state.abEndMs == null -> stringResource(R.string.precision_set_b)
                else -> stringResource(R.string.precision_clear_ab)
            },
        ) { if (state.abStartMs != null && state.abEndMs != null) controller.clearAb() else controller.setAbPoint() }
        Text(
            listOfNotNull(
                state.frameRate?.let { Formatters.frameRate(it) },
                stringResource(R.string.precision_dropped, state.decoder.droppedFrames),
            ).joinToString(" · "),
            style = HudNumerals, color = Color.White.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun PrecisionButton(label: String, onClick: () -> Unit) {
    val feedback = LocalFeedback.current
    TextButton(onClick = { feedback.tick(); onClick() }) { Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge) }
}
