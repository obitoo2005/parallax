package com.parallax.player.ui.space

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.BuildConfig
import com.parallax.player.R
import com.parallax.player.data.repo.ScanState
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.VideoSurfaceKind
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.ScreenHeader
import com.parallax.player.ui.player.labelRes
import com.parallax.player.data.settings.ControlMode
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.Palettes
import java.text.DateFormat
import java.util.Date

@Composable
fun SpaceScreen(
    onOpenCapabilities: () -> Unit,
    onOpenPlaybackSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDna: () -> Unit,
    onOpenTimeMachine: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenParallel: () -> Unit,
    onRescan: () -> Unit,
    viewModel: SpaceViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val scan by viewModel.scanState.collectAsStateWithLifecycle()
    val hidden by viewModel.hidden.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    var confirmClear by remember { mutableStateOf(false) }
    val s = settings ?: return LoadingState()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.nav_space))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            // Library summary, all measured.
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surfaceRaised).padding(16.dp)) {
                Stat(stats.videoCount.toString(), pluralStringResource(R.plurals.stat_videos, stats.videoCount), Modifier.weight(1f))
                Stat(Formatters.bytes(stats.totalBytes), stringResource(R.string.stat_storage), Modifier.weight(1f))
                Stat(Formatters.duration(stats.watchedMs), stringResource(R.string.stat_watched), Modifier.weight(1f))
                Stat(stats.momentCount.toString(), pluralStringResource(R.plurals.stat_moments, stats.momentCount), Modifier.weight(1f))
            }
            if (stats.unprobed > 0) {
                Text(pluralStringResource(R.plurals.space_unprobed, stats.unprobed, stats.unprobed), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 6.dp))
            }

            Section(stringResource(R.string.space_appearance))
            ThemePicker(s.themeKey) { key -> viewModel.update { it.copy(themeKey = key) } }
            Toggle(stringResource(R.string.setting_reduce_motion), s.reduceMotion) { v -> viewModel.update { it.copy(reduceMotion = v) } }

            Section(stringResource(R.string.space_playback))
            NavRow(stringResource(R.string.space_playback_settings), stringResource(R.string.space_playback_settings_body), onOpenPlaybackSettings)
            NavRow(stringResource(R.string.dna_title), stringResource(R.string.dna_nav_body), onOpenDna)
            NavRow(stringResource(R.string.tm_title), stringResource(R.string.tm_nav_body), onOpenTimeMachine)
            NavRow(stringResource(R.string.parallel_title), stringResource(R.string.parallel_nav_body), onOpenParallel)
            NavRow(stringResource(R.string.vault_title), stringResource(R.string.vault_nav_body), onOpenVault)

            Section(stringResource(R.string.space_library))
            NavRow(
                stringResource(R.string.space_rescan),
                when (val sc = scan) {
                    ScanState.Scanning -> stringResource(R.string.library_scanning)
                    is ScanState.Done -> stringResource(R.string.space_last_scan, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(sc.atMs)), sc.found)
                    is ScanState.Failed -> sc.message
                    ScanState.Idle -> stringResource(R.string.space_rescan_body)
                },
                onRescan,
            )
            if (hidden.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.space_hidden, hidden.size, hidden.size), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 12.dp))
                hidden.forEach { v ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(v.title, color = p.textSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = { viewModel.unhide(v) }) { Text(stringResource(R.string.action_unhide)) }
                    }
                }
            }

            Section(stringResource(R.string.space_privacy))
            Toggle(stringResource(R.string.setting_history), s.historyEnabled, stringResource(R.string.setting_history_body)) { v -> viewModel.update { it.copy(historyEnabled = v) } }
            NavRow(stringResource(R.string.space_view_history), stringResource(R.string.space_view_history_body), onOpenHistory)
            NavRow(stringResource(R.string.space_clear_history), stringResource(R.string.space_clear_history_body)) { confirmClear = true }
            Text(stringResource(R.string.space_privacy_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(vertical = 8.dp))

            Section(stringResource(R.string.space_device))
            NavRow(stringResource(R.string.space_capabilities), stringResource(R.string.space_capabilities_body), onOpenCapabilities)

            Section(stringResource(R.string.space_about))
            Text(stringResource(R.string.space_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_history_title)) },
            text = { Text(stringResource(R.string.clear_history_body)) },
            confirmButton = { TextButton(onClick = { viewModel.clearHistory(); confirmClear = false }) { Text(stringResource(R.string.action_clear)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = p.textPrimary, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = p.textSecondary, maxLines = 1)
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalPalette.current.accent,
        modifier = Modifier.padding(top = 24.dp, bottom = 6.dp),
    )
}

@Composable
private fun NavRow(title: String, body: String?, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.textSecondary)
    }
}

@Composable
internal fun Toggle(title: String, checked: Boolean, body: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(selected: String, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Palettes.all.forEach { palette ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelect(palette.key) }) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.background)
                        .border(if (palette.key == selected) 2.dp else 1.dp, if (palette.key == selected) p.accent else p.hairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(palette.accent))
                }
                Text(palette.name, style = MaterialTheme.typography.labelMedium, color = if (palette.key == selected) p.textPrimary else p.textSecondary, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(title, style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
        }
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit, viewModel: SpaceViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    SubPage(stringResource(R.string.space_playback_settings), onBack) {
        val s: AppSettings = settings ?: return@SubPage LoadingState()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Section(stringResource(R.string.settings_controls))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlMode.entries.forEach { m ->
                    FilterChip(selected = s.controlMode == m, onClick = { viewModel.update { it.copy(controlMode = m) } }, label = { Text(stringResource(m.labelRes())) })
                }
            }
            SliderSetting(stringResource(R.string.setting_skip, s.skipSeconds), s.skipSeconds.toFloat(), 5f..60f, 10) { v -> viewModel.update { it.copy(skipSeconds = v.toInt()) } }
            SliderSetting(stringResource(R.string.setting_double_tap, s.doubleTapSeekSeconds), s.doubleTapSeekSeconds.toFloat(), 5f..60f, 10) { v -> viewModel.update { it.copy(doubleTapSeekSeconds = v.toInt()) } }
            SliderSetting(stringResource(R.string.setting_boost, s.longPressSpeed.toString()), s.longPressSpeed, 1.25f..4f, 10) { v -> viewModel.update { it.copy(longPressSpeed = (v * 4).toInt() / 4f) } }
            SliderSetting(stringResource(R.string.setting_default_speed, s.defaultSpeed.toString()), s.defaultSpeed, 0.5f..2f, 5) { v -> viewModel.update { it.copy(defaultSpeed = (v * 4).toInt() / 4f) } }

            Section(stringResource(R.string.settings_gestures))
            Toggle(stringResource(R.string.setting_gesture_seek), s.gestureSeek) { v -> viewModel.update { it.copy(gestureSeek = v) } }
            Toggle(stringResource(R.string.setting_gesture_double_tap), s.gestureDoubleTap) { v -> viewModel.update { it.copy(gestureDoubleTap = v) } }
            Toggle(stringResource(R.string.setting_gesture_brightness), s.gestureBrightness) { v -> viewModel.update { it.copy(gestureBrightness = v) } }
            Toggle(stringResource(R.string.setting_gesture_volume), s.gestureVolume) { v -> viewModel.update { it.copy(gestureVolume = v) } }
            Toggle(stringResource(R.string.setting_gesture_zoom), s.gestureZoom) { v -> viewModel.update { it.copy(gestureZoom = v) } }
            Toggle(stringResource(R.string.setting_gesture_boost), s.gestureLongPressBoost) { v -> viewModel.update { it.copy(gestureLongPressBoost = v) } }
            Toggle(stringResource(R.string.setting_left_handed), s.leftHanded, stringResource(R.string.setting_left_handed_body)) { v -> viewModel.update { it.copy(leftHanded = v) } }
            Toggle(stringResource(R.string.setting_haptics), s.haptics) { v -> viewModel.update { it.copy(haptics = v) } }

            Section(stringResource(R.string.settings_behaviour))
            Toggle(stringResource(R.string.setting_resume), s.resumePlayback) { v -> viewModel.update { it.copy(resumePlayback = v) } }
            SliderSetting(stringResource(R.string.setting_completion, (s.completionThreshold * 100).toInt()), s.completionThreshold, 0.8f..1f, 3) { v -> viewModel.update { it.copy(completionThreshold = v) } }
            Toggle(stringResource(R.string.setting_keep_screen_on), s.keepScreenOn) { v -> viewModel.update { it.copy(keepScreenOn = v) } }
            Toggle(stringResource(R.string.setting_background), s.backgroundPlayback, stringResource(R.string.setting_background_body)) { v -> viewModel.update { it.copy(backgroundPlayback = v) } }
            Toggle(stringResource(R.string.setting_auto_pip), s.autoPip) { v -> viewModel.update { it.copy(autoPip = v) } }
            Toggle(stringResource(R.string.setting_auto_rotate), s.autoRotate) { v -> viewModel.update { it.copy(autoRotate = v) } }
            Toggle(stringResource(R.string.setting_time_machine), s.timeMachine, stringResource(R.string.setting_time_machine_body)) { v -> viewModel.update { it.copy(timeMachine = v) } }
            Toggle(stringResource(R.string.setting_skip_hidden_scenes), s.skipHiddenScenes, stringResource(R.string.setting_skip_hidden_scenes_body)) { v -> viewModel.update { it.copy(skipHiddenScenes = v) } }
            Toggle(stringResource(R.string.setting_analyze_background), s.analyzeInBackground, stringResource(R.string.setting_analyze_background_body)) { v -> viewModel.update { it.copy(analyzeInBackground = v) } }

            Section(stringResource(R.string.settings_picture))
            Toggle(
                stringResource(R.string.setting_surface_view),
                s.surfaceKind == VideoSurfaceKind.SURFACE,
                stringResource(R.string.setting_surface_view_body),
            ) { v -> viewModel.update { it.copy(surfaceKind = if (v) VideoSurfaceKind.SURFACE else VideoSurfaceKind.TEXTURE) } }
            Toggle(stringResource(R.string.more_ambient), s.ambientLight, enabled = s.surfaceKind == VideoSurfaceKind.TEXTURE) { v -> viewModel.update { it.copy(ambientLight = v) } }
            SliderSetting(stringResource(R.string.setting_ambient_intensity, (s.ambientIntensity * 100).toInt()), s.ambientIntensity, 0.1f..1f, 8) { v -> viewModel.update { it.copy(ambientIntensity = v) } }
            Text(stringResource(R.string.settings_background_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun SliderSetting(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onCommit: (Float) -> Unit) {
    val p = LocalPalette.current
    var v by remember(value) { mutableFloatStateOf(value) }
    Text(label, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, modifier = Modifier.padding(top = 10.dp))
    Slider(value = v, onValueChange = { v = it }, valueRange = range, steps = steps, onValueChangeFinished = { onCommit(v) })
}

@Composable
fun HistoryScreen(onBack: () -> Unit, viewModel: SpaceViewModel = hiltViewModel()) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    SubPage(stringResource(R.string.space_view_history), onBack) {
        if (sessions.isEmpty()) {
            MessageState(Icons.Rounded.History, stringResource(R.string.history_empty_title), stringResource(R.string.history_empty_body))
            return@SubPage
        }
        Text(
            stringResource(R.string.history_total, Formatters.duration(stats.watchedMs), sessions.size),
            style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(sessions, key = { it.id }) { s ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(format.format(Date(s.startedAtMs)), style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
                    Text(
                        stringResource(R.string.history_session, Formatters.duration(s.watchedMs), Formatters.duration(s.startPositionMs), Formatters.duration(s.endPositionMs), s.speed.toString()),
                        style = HudNumerals, color = p.textSecondary,
                    )
                }
                HorizontalDivider(color = p.hairline)
            }
        }
    }
}

@Composable
fun CapabilitiesScreen(onBack: () -> Unit, viewModel: SpaceViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.loadCapabilities() }
    val report by viewModel.report.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    SubPage(stringResource(R.string.space_capabilities), onBack) {
        val r = report ?: return@SubPage LoadingState()
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item {
                Text(stringResource(R.string.cap_android, r.sdkInt), color = p.textPrimary, style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.cap_hdr, r.hdrTypes.joinToString().ifEmpty { stringResource(R.string.value_none) }),
                    color = p.textPrimary, style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(R.string.cap_refresh, r.displayRefreshRates.joinToString { "%.0f Hz".format(it) }.ifEmpty { stringResource(R.string.value_unknown) }),
                    color = p.textPrimary, style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(R.string.cap_pip, stringResource(if (r.pictureInPicture) R.string.value_yes else R.string.value_no)),
                    color = p.textPrimary, style = MaterialTheme.typography.bodyLarge,
                )
                Text(stringResource(R.string.cap_decoders), style = MaterialTheme.typography.labelSmall, color = p.accent, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
            }
            items(r.decoders, key = { it.name + it.mime }) { d ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text("${Formatters.codecName(d.mime) ?: d.mime} · ${stringResource(if (d.hardware) R.string.cap_hardware else R.string.cap_software)}", color = p.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        listOfNotNull(
                            d.name,
                            if (d.maxWidth != null && d.maxHeight != null) "${d.maxWidth}×${d.maxHeight}" else null,
                            d.maxFps?.let { "$it fps" },
                            if (d.supportsHdr10) "HDR10" else null,
                        ).joinToString(" · "),
                        style = HudNumerals, color = p.textSecondary,
                    )
                }
            }
        }
    }
}
