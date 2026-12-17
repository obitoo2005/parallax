package com.parallax.player.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.LocalActivityBridge
import com.parallax.player.R
import com.parallax.player.data.settings.VideoSurfaceKind
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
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
    data class Size(val fit: FitMode) : Hud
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
    val shadow by viewModel.shadow.collectAsStateWithLifecycle()
    // Private Space videos never appear in screenshots, recordings or the recent-apps preview.
    com.parallax.player.ui.vault.SecureWindow(state.uri?.scheme == com.parallax.player.vault.VAULT_SCHEME)
    val bridge = LocalActivityBridge.current
    val activity = LocalActivity.current
    val context = LocalContext.current
    val view = LocalView.current
    val feedback = LocalFeedback.current
    val accessibility = LocalAccessibilityManager.current
    val reduceMotion = LocalReduceMotion.current
    val fadeEnter = remember(reduceMotion) {
        if (reduceMotion) EnterTransition.None else fadeIn(tween(110), initialAlpha = 0.55f)
    }
    val fadeExit = remember(reduceMotion) {
        if (reduceMotion) ExitTransition.None else fadeOut(tween(100))
    }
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
    var microscopeAt by remember { mutableLongStateOf(-1L) }

    fun rotatePlayer() {
        val landscape = activity?.resources?.configuration?.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    fun togglePlayback() {
        val latest = c.state.value
        feedback.toggle(!latest.playWhenReady || latest.isEnded)
        c.togglePlay()
        interactionTick++
    }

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

    // Never remove the seek target from under a finger or while inspecting a frame.
    val inspecting = scrubPreviewMs >= 0 || microscopeAt >= 0
    LaunchedEffect(controlsVisible, state.isPlaying, interactionTick, panel, shadow != null, inspecting) {
        if (controlsVisible && state.isPlaying && panel == PlayerPanel.NONE && !inspecting) {
            val duration = if (shadow != null) 2_000L else 3_500L
            delay(accessibility?.calculateRecommendedTimeoutMillis(duration, true, true, true) ?: duration)
            controlsVisible = false
        }
    }
    LaunchedEffect(hud, inspecting) {
        if (hud != null && hud !is Hud.Boost && !inspecting) { delay(900); hud = null }
    }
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

    BackHandler(enabled = panel != PlayerPanel.NONE || locked || microscopeAt >= 0 || shadow != null) {
        if (microscopeAt >= 0) microscopeAt = -1
        else if (panel != PlayerPanel.NONE) panel = PlayerPanel.NONE
        else if (locked) { controlsVisible = true; interactionTick++ }
        else if (shadow != null) viewModel.leaveShadowRoom()
    }

    if (!state.hasMedia) {
        Box(Modifier.fillMaxSize().background(palette.surface).safeDrawingPadding()) {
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

    val currentToggle by rememberUpdatedState(::togglePlayback)
    val currentFeedback by rememberUpdatedState(feedback)
    val gestures = remember(c, activity) {
        object : PlayerGestureHandler {
            override fun acceptsDoubleTap() = !locked && currentSettings.gestureDoubleTap

            override fun onTap() {
                controlsVisible = !controlsVisible
                interactionTick++
            }
            override fun onDoubleTap(side: Side) {
                if (locked || !currentSettings.gestureDoubleTap) { onTap(); return }
                val seconds = currentSettings.doubleTapSeekSeconds
                if (side == Side.CENTER) { currentToggle(); return }
                currentFeedback.select()
                val forward = side == Side.RIGHT
                hud = Hud.DoubleTap(forward, seconds)
                c.seekBy((if (forward) seconds else -seconds) * 1000L)
                interactionTick++
            }
            override fun onLongPressStart() {
                if (locked || !currentSettings.gestureLongPressBoost || !currentState.isPlaying) return
                preBoostSpeed = currentState.speed
                c.setSpeed(currentSettings.longPressSpeed)
                hud = Hud.Boost(currentSettings.longPressSpeed)
                currentFeedback.hold()
            }
            override fun onLongPressEnd() {
                if (hud is Hud.Boost) { c.setSpeed(preBoostSpeed); hud = null }
            }
            override fun onHorizontalDragStart() {
                if (locked || !currentSettings.gestureSeek || !currentState.hasDuration) return
                dragFromMs = c.positionNow()
                currentFeedback.tick()
            }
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
                if (!cancelled && scrubPreviewMs >= 0 && hud is Hud.Seek) {
                    currentFeedback.select()
                    c.seekTo(scrubPreviewMs)
                    interactionTick++
                } else if (hud is Hud.Seek) hud = null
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
                        if (v != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                            currentFeedback.tick()
                        }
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

        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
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
            PlaybackCaptions(viewModel, settings.subtitleStyle, liftForControls = controlsVisible && !locked)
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

            shadow?.let { ShadowNotice(it, onDismiss = viewModel.shadowRoom::clearNotice, modifier = Modifier.align(Alignment.TopCenter)) }
            if (state.isBuffering && (!controlsVisible || locked || (shadow != null && settings.shadowMinimal))) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(42.dp), color = Color.White, strokeWidth = 2.dp)
            }

            if (locked) {
                AnimatedVisibility(controlsVisible, enter = fadeEnter, exit = fadeExit, modifier = Modifier.align(Alignment.CenterStart)) {
                    IconButton(
                        onClick = { locked = false; feedback.toggle(false); interactionTick++ },
                        modifier = Modifier.safeDrawingPadding().padding(16.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                    ) { Icon(Icons.Rounded.Lock, stringResource(R.string.cd_unlock), tint = Color.White) }
                }
            } else {
                val room = shadow
                if (room != null && settings.shadowMinimal) {
                    AnimatedVisibility(controlsVisible, enter = fadeEnter, exit = fadeExit) {
                        ShadowControls(
                            session = room,
                            state = state,
                            progress = c.progress,
                            alpha = 1f - 0.7f * settings.shadowDarkness,
                            onTogglePlay = ::togglePlayback,
                            onSeek = { c.seekTo(it); interactionTick++ },
                            onSettings = { panel = PlayerPanel.SHADOW },
                            onLeave = { viewModel.leaveShadowRoom(); interactionTick++ },
                        )
                    }
                } else AnimatedVisibility(
                    controlsVisible, enter = fadeEnter, exit = fadeExit,
                    modifier = Modifier.graphicsLayer { alpha = if (room != null) 1f - 0.7f * settings.shadowDarkness else 1f },
                ) {
                    Controls(
                        state = state,
                        mode = settings.controlMode,
                        skipSeconds = settings.skipSeconds,
                        watched = watched,
                        momentPositions = remember(moments) { moments.map { it.startMs } },
                        scrubPreviewMs = scrubPreviewMs,
                        onBack = onClose,
                        onPanel = { panel = it; feedback.select(); interactionTick++ },
                        onLock = { locked = true; feedback.toggle(true); interactionTick++ },
                        onFit = {
                            fit = FitMode.entries[(fit.ordinal + 1) % FitMode.entries.size]
                            zoom = 1f
                            pan = Offset.Zero
                            hud = Hud.Size(fit)
                            feedback.select()
                            interactionTick++
                        },
                        fit = fit,
                        onCast = if (state.uri?.scheme == com.parallax.player.vault.VAULT_SCHEME) null else {
                            {
                                // Let Android choose the display. Never share a local URI or start a cast automatically.
                                runCatching { context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) }
                                    .onSuccess { feedback.select() }
                                    .onFailure {
                                        feedback.reject()
                                        viewModel.showMessage(context.getString(R.string.player_cast_unavailable))
                                    }
                            }
                        },
                        onTogglePlay = ::togglePlayback,
                        onSkip = { feedback.select(); c.seekBy(it); interactionTick++ },
                        onSeekPreview = { scrubPreviewMs = it },
                        onSeekCommit = { feedback.select(); c.seekTo(it); scrubPreviewMs = -1; interactionTick++ },
                        onSeekCancel = { scrubPreviewMs = -1 },
                        onMicroscope = if (state.uri == null || state.uri?.scheme == com.parallax.player.vault.VAULT_SCHEME) null
                            else { ms -> feedback.hold(); microscopeAt = ms },
                        showTransport = hud == null,
                        controller = c,
                    )
                }
            }

            hud?.let { HudBubble(it, Modifier.align(Alignment.Center)) }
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
                Box(Modifier.fillMaxSize().background(palette.surface).safeDrawingPadding()) {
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
        val dialogue by viewModel.dialogue.collectAsStateWithLifecycle()
        PlayerPanelSheet(
            panel = panel,
            state = state,
            settings = settings,
            dialogue = dialogue,
            viewModel = viewModel,
            onLoadSubtitle = { subtitleLauncher.launch(SUBTITLE_TYPES) },
            onLoadSecondary = { secondaryLauncher.launch(SUBTITLE_TYPES) },
            onExport = { exportLauncher.launch(exportName(dialogue.fileName)) },
            onOpenPanel = { feedback.select(); panel = it },
            onRotate = { panel = PlayerPanel.NONE; rotatePlayer() },
            onPip = {
                panel = PlayerPanel.NONE
                if (activity == null || !enterPip(activity, state.aspectRatio)) {
                    viewModel.showMessage(context.getString(R.string.player_pip_unavailable))
                }
            },
            onMoment = { panel = PlayerPanel.NONE; viewModel.saveMoment(palette.accent.toArgb()) },
            onDismiss = { panel = PlayerPanel.NONE },
        )
    }
}

@Composable
private fun PlaybackCaptions(
    viewModel: PlayerViewModel,
    style: com.parallax.player.data.settings.SubtitleStyle,
    liftForControls: Boolean,
) {
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    SubtitleOverlay(overlay, style, liftForControls)
}

private val SUBTITLE_TYPES = arrayOf("application/x-subrip", "text/vtt", "text/*", "application/octet-stream", "*/*")

/** A new name for an adjusted copy, so the original subtitle file is never replaced. */
private fun exportName(original: String?): String {
    val base = original?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "subtitles"
    return "$base.adjusted.srt"
}

private fun enterPip(activity: Activity, ratio: Float): Boolean {
    val r = ratio.coerceIn(1f / 2.39f, 2.39f)
    return runCatching {
        activity.enterPictureInPictureMode(
            android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational((r * 1000).toInt(), 1000))
                .build(),
        )
    }.getOrDefault(false)
}

@Composable
private fun HudBubble(hud: Hud, modifier: Modifier = Modifier) {
    val text = when (hud) {
        is Hud.Seek -> "${Formatters.duration(hud.targetMs)}\n${if (hud.deltaMs >= 0) "+" else "−"}${Formatters.duration(kotlin.math.abs(hud.deltaMs))}"
        is Hud.Brightness -> stringResource(R.string.hud_brightness, hud.percent)
        is Hud.Volume -> stringResource(R.string.hud_volume, hud.percent)
        is Hud.Zoom -> stringResource(R.string.hud_zoom, hud.percent)
        is Hud.Size -> stringResource(hud.fit.labelRes())
        is Hud.Boost -> stringResource(R.string.hud_boost, hud.speed.toString())
        is Hud.DoubleTap -> stringResource(if (hud.forward) R.string.hud_forward else R.string.hud_back, hud.seconds)
    }
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

fun FitMode.labelRes(): Int = when (this) {
    FitMode.FIT -> R.string.fit_fit
    FitMode.FILL -> R.string.fit_fill
    FitMode.STRETCH -> R.string.fit_stretch
    FitMode.RATIO_16_9 -> R.string.fit_16_9
    FitMode.RATIO_4_3 -> R.string.fit_4_3
    FitMode.RATIO_21_9 -> R.string.fit_21_9
}
