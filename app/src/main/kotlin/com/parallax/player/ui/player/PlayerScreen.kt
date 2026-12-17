package com.parallax.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.LocalActivityBridge
import com.parallax.player.R
import com.parallax.player.data.settings.ControlMode
import com.parallax.player.data.settings.VideoSurfaceKind
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.glassSurface
import com.parallax.player.ui.theme.liquidPress
import com.parallax.player.ui.theme.backdropSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.parallax.player.ui.theme.Palettes
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** How the picture fills the screen. */
enum class FitMode { FIT, FILL, STRETCH, RATIO_16_9, RATIO_4_3, RATIO_21_9 }

enum class PlayerPanel { NONE, AUDIO, SUBTITLES, SPEED, SLEEP, MORE, DIALOGUE, QUEUE, XRAY, PICTURE, PLAYLIST, SCOPE, SHADOW, LENS }

/** What the centre HUD is showing during a gesture. */
private sealed interface Hud {
    data class Seek(val targetMs: Long, val deltaMs: Long) : Hud
    data class Brightness(val percent: Int) : Hud
    data class Volume(val percent: Int) : Hud
    data class Zoom(val percent: Int) : Hud
    data class Boost(val speed: Float) : Hud
    data class DoubleTap(val forward: Boolean, val seconds: Int) : Hud
}

@Composable
fun PlayerScreen(
    onClose: () -> Unit,
    onOpenVideoMicroscope: (uri: String, positionMs: Long, frameRate: Float?) -> Unit = { _, _, _ -> },
    onOpenFocusLens: (uri: String, positionMs: Long) -> Unit = { _, _ -> },
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val moments by viewModel.videoMoments.collectAsStateWithLifecycle()
    val watched by viewModel.watched.collectAsStateWithLifecycle()
    val dialogue by viewModel.dialogue.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val shadow by viewModel.shadow.collectAsStateWithLifecycle()
    // Private Space videos never appear in screenshots, recordings or the recent-apps preview.
    com.parallax.player.ui.vault.SecureWindow(state.uri?.scheme == com.parallax.player.vault.VAULT_SCHEME)
    val bridge = LocalActivityBridge.current
    val activity = LocalActivity.current
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val palette = LocalPalette.current
    val snackbar = remember { SnackbarHostState() }
    val c = viewModel.controller

    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(PlayerPanel.NONE) }
    var fit by remember { mutableStateOf(FitMode.FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var ambientColor by remember { mutableStateOf<Color?>(null) }
    var scrubPreviewMs by remember { mutableLongStateOf(-1L) }
    var dragFromMs by remember { mutableLongStateOf(0L) }

    // region Window: immersive, keep screen on, orientation, PiP bridge
    DisposableEffect(activity) {
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())
        bridge.playerVisible = true
        bridge.onBridgeChanged()
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose {
            insets?.show(WindowInsetsCompat.Type.systemBars())
            window?.attributes = window?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            activity?.requestedOrientation = originalOrientation
            bridge.playerVisible = false
            bridge.onBridgeChanged()
        }
    }
    LaunchedEffect(state.isPlaying, settings.autoPip, state.aspectRatio) {
        bridge.playing = state.isPlaying
        bridge.autoPip = settings.autoPip
        bridge.aspectRatio = state.aspectRatio
        bridge.onBridgeChanged()
    }
    DisposableEffect(state.isPlaying, settings.keepScreenOn) {
        view.keepScreenOn = state.isPlaying && settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    // Auto-rotate to match the video once its size is known.
    LaunchedEffect(state.videoWidth, state.videoHeight, settings.autoRotate, state.dnaPortraitLock) {
        val lock = state.dnaPortraitLock
        if (lock != null && activity != null) {
            activity.requestedOrientation = if (lock) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (settings.autoRotate && state.videoWidth > 0 && state.videoHeight > 0 && activity != null) {
            activity.requestedOrientation = if (state.aspectRatio >= 1f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }
    // endregion

    // Auto-hide controls while playing.
    LaunchedEffect(controlsVisible, state.isPlaying, interactionTick, panel, shadow != null) {
        if (controlsVisible && state.isPlaying && panel == PlayerPanel.NONE) {
            delay(if (shadow != null) 2_000 else 3_500)
            controlsVisible = false
        }
    }
    LaunchedEffect(hud) { if (hud != null && hud !is Hud.Boost) { delay(900); hud = null } }
    // Shadow Room holds back Parallax's own messages.
    val inShadow by rememberUpdatedState(shadow != null)
    LaunchedEffect(Unit) { viewModel.messageFlow.collect { if (!inShadow) snackbar.showSnackbar(it) } }

    // Shadow Room: optionally lower the screen brightness, and put it back afterwards.
    val dimTo = if (shadow != null && settings.shadowDimScreen) settings.shadowDarkness else null
    DisposableEffect(activity, dimTo) {
        val window = activity?.window
        val before = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null && dimTo != null) {
            val system = runCatching {
                android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
            }.getOrDefault(0.5f)
            val base = if (before >= 0f) before else system
            window.attributes = window.attributes.apply { screenBrightness = (base * (1f - 0.75f * dimTo)).coerceIn(0.02f, 1f) }
        }
        onDispose {
            if (window != null && dimTo != null) window.attributes = window.attributes.apply { screenBrightness = before }
        }
    }

    // Cinematic Atmosphere: sample the picture's average colour about once a second.
    LaunchedEffect(settings.ambientLight, settings.surfaceKind, state.hasMedia) {
        ambientColor = null
        if (!settings.ambientLight || settings.surfaceKind != VideoSurfaceKind.TEXTURE) return@LaunchedEffect
        while (true) {
            c.captureTinyFrame(32, 18)?.let { bmp -> ambientColor = Color(averageColor(bmp)); bmp.recycle() }
            delay(1_000)
        }
    }

    val subtitleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::loadSubtitle)
    }
    val secondaryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::loadSecondarySubtitle)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")) { uri ->
        uri?.let(viewModel::exportAdjusted)
    }

    var microscopeAt by remember { mutableLongStateOf(-1L) }
    BackHandler(enabled = panel != PlayerPanel.NONE || locked || microscopeAt >= 0 || shadow != null) {
        if (microscopeAt >= 0) microscopeAt = -1
        else if (panel != PlayerPanel.NONE) panel = PlayerPanel.NONE
        else if (shadow != null) viewModel.leaveShadowRoom()
    }

    if (!state.hasMedia) {
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            MessageState(
                icon = Icons.Rounded.VideocamOff,
                title = stringResource(R.string.player_nothing_title),
                body = stringResource(R.string.player_nothing_body),
                primaryLabel = stringResource(R.string.action_back),
                onPrimary = onClose,
            )
        }
        return
    }

    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val currentState by rememberUpdatedState(state)
    val currentSettings by rememberUpdatedState(settings)
    var volumeAccumulator by remember { mutableFloatStateOf(0f) }
    var preBoostSpeed by remember { mutableFloatStateOf(1f) }

    val gestures = remember(c, activity) {
        object : PlayerGestureHandler {
            override fun onTap() {
                controlsVisible = !controlsVisible
                interactionTick++
            }
            override fun onDoubleTap(side: Side) {
                if (locked || !currentSettings.gestureDoubleTap) { onTap(); return }
                val seconds = currentSettings.doubleTapSeekSeconds
                when (side) {
                    Side.LEFT -> { c.seekBy(-seconds * 1000L); hud = Hud.DoubleTap(false, seconds) }
                    Side.RIGHT -> { c.seekBy(seconds * 1000L); hud = Hud.DoubleTap(true, seconds) }
                    Side.CENTER -> c.togglePlay()
                }
                if (currentSettings.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            override fun onLongPressStart() {
                if (locked || !currentSettings.gestureLongPressBoost || !currentState.isPlaying) return
                preBoostSpeed = currentState.speed
                c.setSpeed(currentSettings.longPressSpeed)
                hud = Hud.Boost(currentSettings.longPressSpeed)
                if (currentSettings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            override fun onLongPressEnd() {
                if (hud is Hud.Boost) { c.setSpeed(preBoostSpeed); hud = null }
            }
            override fun onHorizontalDragStart() { scrubPreviewMs = c.positionNow(); dragFromMs = scrubPreviewMs }
            override fun onHorizontalDrag(totalFraction: Float) {
                if (locked || !currentSettings.gestureSeek || !currentState.hasDuration) return
                // A full-width swipe covers 90 seconds or the whole video if shorter.
                val span = minOf(90_000L, currentState.durationMs)
                val delta = (totalFraction * span).toLong()
                val target = (dragFromMs + delta).coerceIn(0, currentState.durationMs)
                scrubPreviewMs = target
                hud = Hud.Seek(target, target - dragFromMs)
            }
            override fun onHorizontalDragEnd(cancelled: Boolean) {
                if (!cancelled && scrubPreviewMs >= 0 && hud is Hud.Seek) c.seekTo(scrubPreviewMs)
                scrubPreviewMs = -1
            }
            override fun onVerticalDrag(side: Side, deltaFraction: Float) {
                if (locked) return
                val leftIsBrightness = !currentSettings.leftHanded
                val brightnessSide = if (leftIsBrightness) Side.LEFT else Side.RIGHT
                if (side == brightnessSide && currentSettings.gestureBrightness) {
                    val window = activity?.window ?: return
                    val lp = window.attributes
                    val current = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
                    val next = (current + deltaFraction).coerceIn(0.01f, 1f)
                    lp.screenBrightness = next
                    window.attributes = lp
                    hud = Hud.Brightness((next * 100).roundToInt())
                } else if (side != brightnessSide && currentSettings.gestureVolume) {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    volumeAccumulator += deltaFraction * max
                    val steps = volumeAccumulator.toInt()
                    if (steps != 0) {
                        volumeAccumulator -= steps
                        val v = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + steps).coerceIn(0, max)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                    }
                    hud = Hud.Volume((audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt())
                }
            }
            override fun onVerticalDragEnd() { volumeAccumulator = 0f }
            override fun onZoom(zoomChange: Float, panChange: Offset) {
                if (locked || !currentSettings.gestureZoom) return
                zoom = (zoom * zoomChange).coerceIn(1f, 6f)
                pan = if (zoom <= 1f) Offset.Zero else pan + panChange
                hud = Hud.Zoom((zoom * 100).roundToInt())
            }
            override fun onZoomEnd() {}
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Ambient glow behind a letterboxed picture.
        ambientColor?.takeIf { shadow == null }?.let { glow ->
            val intensity by animateFloatAsState(settings.ambientIntensity, label = "ambient")
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(listOf(glow.copy(alpha = 0.55f * intensity), Color.Transparent)),
                ),
            )
        }

        // The glass controls blur the video itself, where the video is drawn in a way that can be recorded.
        val videoBackdrop = remember { com.parallax.player.ui.theme.BackdropState() }
        val canBlurVideo = settings.surfaceKind == VideoSurfaceKind.TEXTURE && com.parallax.player.ui.theme.BlurSupported
        BoxWithConstraints(
            Modifier.fillMaxSize().clipToBounds()
                .then(if (canBlurVideo) Modifier.backdropSource(videoBackdrop) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val screenRatio = maxWidth / maxHeight
            val videoRatio = when (fit) {
                FitMode.RATIO_16_9 -> 16f / 9f
                FitMode.RATIO_4_3 -> 4f / 3f
                FitMode.RATIO_21_9 -> 21f / 9f
                else -> state.aspectRatio
            }
            val surfaceModifier = when (fit) {
                FitMode.STRETCH -> Modifier.fillMaxSize()
                FitMode.FILL -> if (videoRatio > screenRatio) Modifier.requiredSize(maxHeight * videoRatio, maxHeight)
                    else Modifier.requiredSize(maxWidth, maxWidth / videoRatio)
                else -> Modifier.aspectRatio(videoRatio)
            }
            VideoSurface(
                controller = c,
                kind = settings.surfaceKind,
                modifier = surfaceModifier.graphicsLayer {
                    scaleX = zoom; scaleY = zoom
                    translationX = pan.x; translationY = pan.y
                },
            )
        }

        if (!bridge.inPictureInPicture) {
            SubtitleOverlay(overlay, settings.subtitleStyle, liftForControls = controlsVisible && !locked)
            if (settings.showSpectrum && shadow == null) {
                com.parallax.player.ui.audio.SpectrumAnalyzer(
                    viewModel.controller.audioTap,
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.6f)
                        .padding(bottom = if (controlsVisible && !locked) 132.dp else 12.dp),
                    bands = 48, height = 40.dp, compact = true, color = Color.White.copy(alpha = 0.8f),
                )
            }

            // Gesture layer sits above the picture and below the controls.
            Box(Modifier.fillMaxSize().playerGestures(enabled = true, handler = gestures))

            hud?.let { HudBubble(it, Modifier.align(Alignment.Center)) }
            shadow?.let { ShadowNotice(it, onDismiss = viewModel.shadowRoom::clearNotice, modifier = Modifier.align(Alignment.TopCenter)) }
            if (state.isBuffering) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(42.dp), color = Color.White, strokeWidth = 2.dp)
            }

            if (locked) {
                AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.CenterStart)) {
                    IconButton(
                        onClick = { locked = false; interactionTick++ },
                        modifier = Modifier.safeDrawingPadding().padding(16.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                    ) { Icon(Icons.Rounded.Lock, stringResource(R.string.cd_unlock), tint = Color.White) }
                }
            } else {
                val room = shadow
                if (room != null && settings.shadowMinimal) {
                    AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut()) {
                        ShadowControls(
                            session = room,
                            state = state,
                            progress = c.progress,
                            alpha = 1f - 0.7f * settings.shadowDarkness,
                            onTogglePlay = { c.togglePlay(); interactionTick++ },
                            onSeek = { c.seekTo(it); interactionTick++ },
                            onSettings = { panel = PlayerPanel.SHADOW },
                            onLeave = { viewModel.leaveShadowRoom(); interactionTick++ },
                        )
                    }
                } else AnimatedVisibility(
                    controlsVisible, enter = fadeIn(), exit = fadeOut(),
                    modifier = Modifier.graphicsLayer { alpha = if (room != null) 1f - 0.7f * settings.shadowDarkness else 1f },
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(com.parallax.player.ui.theme.LocalBackdrop provides (if (canBlurVideo) videoBackdrop else null)) {
                    Controls(
                        state = state,
                        mode = settings.controlMode,
                        skipSeconds = settings.skipSeconds,
                        watched = watched,
                        momentPositions = moments.map { it.startMs },
                        scrubPreviewMs = scrubPreviewMs,
                        onBack = onClose,
                        onPanel = { panel = it; interactionTick++ },
                        onLock = { locked = true; interactionTick++ },
                        onFit = { fit = FitMode.entries[(fit.ordinal + 1) % FitMode.entries.size]; zoom = 1f; pan = Offset.Zero; interactionTick++ },
                        fit = fit,
                        onRotate = {
                            activity?.requestedOrientation = if (activity?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            interactionTick++
                        },
                        onPip = { activity?.let { enterPip(it, state.aspectRatio) } },
                        onMoment = { viewModel.saveMoment(palette.accent.toArgb()); interactionTick++ },
                        onSeekPreview = { scrubPreviewMs = it; interactionTick++ },
                        onSeekCommit = { c.seekTo(it); scrubPreviewMs = -1 },
                        onMicroscope = if (state.uri == null || state.uri?.scheme == com.parallax.player.vault.VAULT_SCHEME) null else { ms -> microscopeAt = ms },
                        controller = c,
                    )
                    }
                }
            }

            val microscopeUri = state.uri
            if (microscopeAt >= 0 && microscopeUri != null && state.hasDuration) {
                TimeMicroscopePanel(
                    uri = microscopeUri,
                    durationMs = state.durationMs,
                    frameRate = state.frameRate,
                    startMs = microscopeAt,
                    onJump = { c.seekTo(it); microscopeAt = -1 },
                    onClose = { microscopeAt = -1 },
                    modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding(),
                )
            }

            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 80.dp))

            state.error?.let { message ->
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f))) {
                    MessageState(
                        icon = Icons.Rounded.VideocamOff,
                        title = stringResource(R.string.player_error_title),
                        body = message,
                        primaryLabel = stringResource(R.string.action_retry),
                        onPrimary = { c.clearError(); c.player.prepare(); c.play() },
                        secondaryLabel = if (state.hasNext) stringResource(R.string.player_skip_to_next) else stringResource(R.string.action_back),
                        onSecondary = { c.clearError(); if (state.hasNext) c.next() else onClose() },
                    )
                }
            }
        }
    }

    val playlistVideo = state.videoId
    if (panel == PlayerPanel.SCOPE) {
        // Video Microscope opens on the frame showing now; the player stays paused there.
        LaunchedEffect(Unit) {
            val u = state.uri
            panel = PlayerPanel.NONE
            if (u != null && u.scheme != com.parallax.player.vault.VAULT_SCHEME) {
                viewModel.controller.pause()
                onOpenVideoMicroscope(u.toString(), viewModel.controller.player.currentPosition, state.frameRate)
            }
        }
    } else if (panel == PlayerPanel.LENS) {
        // Focus Lens starts on the frame showing now; the player stays paused there.
        LaunchedEffect(Unit) {
            val u = state.uri
            panel = PlayerPanel.NONE
            if (u != null && u.scheme != com.parallax.player.vault.VAULT_SCHEME) {
                viewModel.controller.pause()
                onOpenFocusLens(u.toString(), viewModel.controller.player.currentPosition)
            }
        }
    } else if (panel == PlayerPanel.PLAYLIST) {
        if (playlistVideo == null) panel = PlayerPanel.NONE
        else {
            // The A-B loop, when set, becomes the range; otherwise the whole video is added.
            val a = state.abStartMs
            val b = state.abEndMs
            val added = stringResource(R.string.playlist_added)
            com.parallax.player.ui.playlists.AddToPlaylistDialog(
                videoId = playlistVideo,
                ranges = if (a != null && b != null) listOf(minOf(a, b) to maxOf(a, b)) else null,
                onDone = { ok -> panel = PlayerPanel.NONE; if (ok) viewModel.showMessage(added) },
            )
        }
    } else if (panel != PlayerPanel.NONE) {
        PlayerPanelSheet(
            panel = panel,
            state = state,
            settings = settings,
            dialogue = dialogue,
            viewModel = viewModel,
            onLoadSubtitle = { subtitleLauncher.launch(SUBTITLE_TYPES) },
            onLoadSecondary = { secondaryLauncher.launch(SUBTITLE_TYPES) },
            onExport = { exportLauncher.launch(exportName(dialogue.fileName)) },
            onOpenPanel = { panel = it },
            onDismiss = { panel = PlayerPanel.NONE },
        )
    }
}

private val SUBTITLE_TYPES = arrayOf("application/x-subrip", "text/vtt", "text/*", "application/octet-stream", "*/*")

/** A new name for an adjusted copy, so the original subtitle file is never replaced. */
private fun exportName(original: String?): String {
    val base = original?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "subtitles"
    return "$base.adjusted.srt"
}

private fun enterPip(activity: Activity, ratio: Float) {
    val r = ratio.coerceIn(1f / 2.39f, 2.39f)
    runCatching {
        activity.enterPictureInPictureMode(
            android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational((r * 1000).toInt(), 1000))
                .build(),
        )
    }
}

@Composable
private fun HudBubble(hud: Hud, modifier: Modifier = Modifier) {
    val text = when (hud) {
        is Hud.Seek -> "${Formatters.duration(hud.targetMs)}\n${if (hud.deltaMs >= 0) "+" else "−"}${Formatters.duration(kotlin.math.abs(hud.deltaMs))}"
        is Hud.Brightness -> stringResource(R.string.hud_brightness, hud.percent)
        is Hud.Volume -> stringResource(R.string.hud_volume, hud.percent)
        is Hud.Zoom -> stringResource(R.string.hud_zoom, hud.percent)
        is Hud.Boost -> stringResource(R.string.hud_boost, hud.speed.toString())
        is Hud.DoubleTap -> stringResource(if (hud.forward) R.string.hud_forward else R.string.hud_back, hud.seconds)
    }
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

@Composable
private fun Controls(
    state: com.parallax.player.playback.PlaybackUiState,
    mode: ControlMode,
    skipSeconds: Int,
    watched: List<com.parallax.core.timeline.TimeRange>,
    momentPositions: List<Long>,
    scrubPreviewMs: Long,
    onBack: () -> Unit,
    onPanel: (PlayerPanel) -> Unit,
    onLock: () -> Unit,
    onFit: () -> Unit,
    fit: FitMode,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onMoment: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onMicroscope: ((Long) -> Unit)?,
    controller: com.parallax.player.playback.PlayerController,
) {
    val minimal = mode == ControlMode.MINIMAL
    val cinema = mode == ControlMode.CINEMA
    val precision = mode == ControlMode.PRECISION
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = if (cinema) 0.35f else 0.6f),
                0.22f to Color.Transparent,
                0.7f to Color.Transparent,
                1f to Color.Black.copy(alpha = if (cinema) 0.45f else 0.7f),
            ),
        ),
    ) {
        // The system bars are hidden here but slide in over the top on a swipe, so the controls keep
        // clear of where they appear.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        val clearOfBars = androidx.compose.foundation.layout.WindowInsets.safeDrawing
            .union(androidx.compose.foundation.layout.WindowInsets.systemBarsIgnoringVisibility)
        Column(Modifier.fillMaxSize().windowInsetsPadding(clearOfBars)) {
            // Top bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), 44.dp, 22.dp, onBack)
                Text(
                    state.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                if (!minimal) {
                    GlassCircle(Icons.Rounded.Headphones, stringResource(R.string.cd_audio), 44.dp, 22.dp, { onPanel(PlayerPanel.AUDIO) })
                    Spacer(Modifier.width(10.dp))
                }
                GlassCircle(Icons.Rounded.MoreHoriz, stringResource(R.string.cd_more), 44.dp, 22.dp, { onPanel(PlayerPanel.MORE) })
            }
            Spacer(Modifier.weight(1f))
            // Centre transport: the gaps shrink on narrow phones so nothing is cut off at the edges.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val showSkipTracks = !minimal && (state.hasNext || state.hasPrevious)
                val fixed = (if (minimal) 72.dp else 64.dp + 56.dp * 2) + if (showSkipTracks) 44.dp * 2 else 0.dp
                val gaps = if (minimal) 1 else if (showSkipTracks) 4 else 2
                val gap = ((maxWidth - 24.dp - fixed) / gaps).coerceIn(6.dp, 22.dp)
                val playSize = if (maxWidth < 340.dp) 64.dp else 72.dp
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSkipTracks) {
                        BarIcon(Icons.Rounded.SkipPrevious, stringResource(R.string.cd_previous), onClick = controller::previous, iconSize = 26.dp, boxSize = 44.dp, enabled = state.hasPrevious)
                    }
                    if (!minimal) {
                        GlassCircle(Icons.Rounded.Replay10, stringResource(R.string.cd_rewind, skipSeconds), 56.dp, 28.dp, { controller.seekBy(-skipSeconds * 1000L) })
                    }
                    GlassCircle(
                        when {
                            state.isEnded -> Icons.Rounded.Replay
                            state.playWhenReady -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        stringResource(if (state.playWhenReady) R.string.cd_pause else R.string.cd_play),
                        playSize, 36.dp, controller::togglePlay,
                    )
                    if (!minimal) {
                        GlassCircle(Icons.Rounded.Forward10, stringResource(R.string.cd_forward, skipSeconds), 56.dp, 28.dp, { controller.seekBy(skipSeconds * 1000L) })
                    }
                    if (showSkipTracks) {
                        BarIcon(Icons.Rounded.SkipNext, stringResource(R.string.cd_next), onClick = controller::next, iconSize = 26.dp, boxSize = 44.dp, enabled = state.hasNext)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // Bottom: precision tools, seek bar, actions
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
                onMicroscope = onMicroscope,
            )
            if (!minimal) {
                // One even slot per button, every icon the same outlined style and size, so the bar
                // fits a narrow phone without cutting off the last buttons.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                        .glassSurface(Palettes.Player, RoundedCornerShape(28.dp), fallbackTint = 0.42f)
                        .height(52.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val slot = Modifier.weight(1f)
                    BarIcon(Icons.Outlined.LockOpen, stringResource(R.string.cd_lock), onLock, slot)
                    BarIcon(Icons.Outlined.Fullscreen, stringResource(R.string.cd_fit, stringResource(fit.labelRes())), onFit, slot, iconSize = 26.dp)
                    Box(slot, contentAlignment = Alignment.Center) {
                        val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        Text(
                            stringResource(R.string.player_speed_label, speedText(state.speed)),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.speed != 1f) Color(0xFFFFD60A) else Color.White,
                            maxLines = 1,
                            modifier = Modifier
                                .liquidPress(press, pressedScale = 1.15f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    interactionSource = press,
                                    indication = androidx.compose.material3.ripple(color = Color.White),
                                    role = Role.Button,
                                    onClick = { onPanel(PlayerPanel.SPEED) },
                                )
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                        )
                    }
                    BarIcon(Icons.Outlined.ClosedCaption, stringResource(R.string.cd_subtitles), { onPanel(PlayerPanel.SUBTITLES) }, slot)
                    BarIcon(Icons.Outlined.Tune, stringResource(R.string.cd_picture), { onPanel(PlayerPanel.PICTURE) }, slot)
                    if (state.sleepAtMs != null || state.sleepAfterCurrent) {
                        BarIcon(Icons.Outlined.Bedtime, stringResource(R.string.cd_sleep), { onPanel(PlayerPanel.SLEEP) }, slot)
                    }
                    BarIcon(Icons.Outlined.BookmarkAdd, stringResource(R.string.cd_save_moment), onMoment, slot)
                    BarIcon(Icons.Outlined.PictureInPictureAlt, stringResource(R.string.cd_pip), onPip, slot)
                    BarIcon(Icons.Outlined.ScreenRotation, stringResource(R.string.cd_rotate), onRotate, slot)
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private fun speedText(speed: Float): String =
    if ((speed * 10f) % 1f == 0f) String.format(java.util.Locale.ROOT, "%.1f", speed) else String.format(java.util.Locale.ROOT, "%.2f", speed)

/** A plain icon button for the player's glass bar: same size everywhere, a small bounce when pressed. */
@Composable
private fun BarIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 23.dp,
    boxSize: Dp = 40.dp,
    enabled: Boolean = true,
) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(boxSize)
                .liquidPress(press, pressedScale = 1.18f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = press,
                    indication = androidx.compose.material3.ripple(color = Color.White),
                    enabled = enabled,
                    role = Role.Button, onClickLabel = contentDescription, onClick = onClick,
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.3f), modifier = Modifier.size(iconSize))
        }
    }
}

/** A round see-through button over the video, like the mockup's glass circles. */
@Composable
private fun GlassCircle(icon: ImageVector, contentDescription: String, size: Dp, iconSize: Dp, onClick: () -> Unit) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.size(size)
            .liquidPress(press, pressedScale = 1.12f)
            .glassSurface(Palettes.Player, CircleShape, fallbackTint = 0.38f)
            .clickable(
                interactionSource = press,
                indication = androidx.compose.material3.ripple(color = Color.White),
                role = Role.Button, onClickLabel = contentDescription, onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

/**
 * The time labels and seek bar. They follow the position many times a second, so they read it
 * here and the rest of the controls stay still while the video plays.
 */
@Composable
private fun SeekSection(
    controller: com.parallax.player.playback.PlayerController,
    scrubPreviewMs: Long,
    precision: Boolean,
    durationMs: Long?,
    watched: List<com.parallax.core.timeline.TimeRange>,
    markers: List<Long>,
    abStart: Long?,
    abEnd: Long?,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onMicroscope: ((Long) -> Unit)?,
) {
    val progress by controller.progress.collectAsStateWithLifecycle()
    val shownPosition = if (scrubPreviewMs >= 0) scrubPreviewMs else progress.positionMs
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (precision) Formatters.precise(shownPosition) else Formatters.duration(shownPosition),
            style = HudNumerals, color = Color.White,
        )
        Spacer(Modifier.weight(1f))
        Text(Formatters.duration(durationMs), style = HudNumerals, color = Color.White.copy(alpha = 0.75f))
    }
    SeekBar(
        positionMs = shownPosition,
        durationMs = durationMs ?: 0,
        bufferedMs = progress.bufferedMs,
        watched = watched,
        markers = markers,
        abStart = abStart,
        abEnd = abEnd,
        onPreview = onSeekPreview,
        onCommit = onSeekCommit,
        modifier = Modifier.padding(horizontal = 8.dp),
        onLongPress = onMicroscope,
        longPressLabel = stringResource(R.string.microscope_open),
    )
}

@Composable
private fun PrecisionStrip(state: com.parallax.player.playback.PlaybackUiState, controller: com.parallax.player.playback.PlayerController) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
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
        Spacer(Modifier.weight(1f))
        val d = state.decoder
        Text(
            listOfNotNull(
                state.frameRate?.let { Formatters.frameRate(it) },
                stringResource(R.string.precision_dropped, d.droppedFrames),
            ).joinToString(" · "),
            style = HudNumerals,
            color = Color.White.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun PrecisionButton(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge) }
}

fun FitMode.labelRes(): Int = when (this) {
    FitMode.FIT -> R.string.fit_fit
    FitMode.FILL -> R.string.fit_fill
    FitMode.STRETCH -> R.string.fit_stretch
    FitMode.RATIO_16_9 -> R.string.fit_16_9
    FitMode.RATIO_4_3 -> R.string.fit_4_3
    FitMode.RATIO_21_9 -> R.string.fit_21_9
}
