package com.parallax.player.ui.space

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.unit.dp
import com.parallax.player.ui.components.ChoicePill
import com.parallax.player.ui.feedback.LocalFeedback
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
        ScreenHeader(stringResource(R.string.nav_space), showSearch = false) {
            IconButton(onClick = onOpenPlaybackSettings) {
                Icon(Icons.Outlined.Tune, stringResource(R.string.space_playback_settings), tint = p.textPrimary)
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Summary(stats)
            Section(stringResource(R.string.space_appearance))
            ThemePicker(s.themeKey) { key -> viewModel.update { it.copy(themeKey = key) } }
            Spacer(Modifier.height(14.dp))
            NavRow(stringResource(R.string.space_playback_settings), stringResource(R.string.space_playback_settings_body), Icons.Outlined.PlayArrow, onOpenPlaybackSettings)
            NavRow(stringResource(R.string.dna_title), stringResource(R.string.dna_nav_body), Icons.Outlined.Tune, onOpenDna)
            NavRow(stringResource(R.string.tm_title), stringResource(R.string.tm_nav_body), Icons.Outlined.History, onOpenTimeMachine)
            NavRow(stringResource(R.string.parallel_title), stringResource(R.string.parallel_nav_body), Icons.Outlined.Compare, onOpenParallel)
            NavRow(stringResource(R.string.vault_title), stringResource(R.string.vault_nav_body), Icons.Outlined.Lock, onOpenVault)
            Toggle(stringResource(R.string.setting_reduce_motion), s.reduceMotion) { v -> viewModel.update { it.copy(reduceMotion = v) } }
            var extras by remember { mutableStateOf(false) }
            Box {
                NavRow(stringResource(R.string.lp_more_themes), Palettes.byKey(s.themeKey).name, Icons.Outlined.Palette) { extras = true }
                DropdownMenu(expanded = extras, onDismissRequest = { extras = false }) {
                    Palettes.all.forEach { palette ->
                        DropdownMenuItem(
                            text = { Text(palette.name) },
                            leadingIcon = { Box(Modifier.size(22.dp).background(palette.background, CircleShape).border(2.dp, palette.accent, CircleShape)) },
                            trailingIcon = { if (s.themeKey == palette.key) Icon(Icons.Outlined.Check, null) },
                            onClick = { viewModel.update { it.copy(themeKey = palette.key) }; extras = false },
                        )
                    }
                }
            }

            Section(stringResource(R.string.space_library))
            NavRow(
                stringResource(R.string.space_rescan),
                when (val sc = scan) {
                    ScanState.Scanning -> stringResource(R.string.library_scanning)
                    is ScanState.Done -> stringResource(R.string.space_last_scan, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(sc.atMs)), sc.found)
                    is ScanState.Failed -> sc.message
                    ScanState.Idle -> stringResource(R.string.space_rescan_body)
                },
                Icons.Outlined.Refresh, onRescan,
            )
            if (stats.unprobed > 0) {
                Text(pluralStringResource(R.plurals.space_unprobed, stats.unprobed, stats.unprobed), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 6.dp))
            }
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
            NavRow(stringResource(R.string.space_view_history), stringResource(R.string.space_view_history_body), Icons.Outlined.History, onOpenHistory)
            NavRow(stringResource(R.string.space_clear_history), stringResource(R.string.space_clear_history_body), Icons.Outlined.DeleteOutline) { confirmClear = true }
            Text(stringResource(R.string.space_privacy_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(vertical = 8.dp))

            Section(stringResource(R.string.space_device))
            NavRow(stringResource(R.string.space_capabilities), stringResource(R.string.space_capabilities_body), Icons.Outlined.Smartphone, onOpenCapabilities)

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
private fun Summary(stats: SpaceStats) {
    val metrics = listOf(
        Triple(Icons.Outlined.PlayArrow, stats.videoCount.toString(), pluralStringResource(R.plurals.stat_videos, stats.videoCount)),
        Triple(Icons.Outlined.Storage, Formatters.bytes(stats.totalBytes), stringResource(R.string.stat_storage)),
        Triple(Icons.Outlined.Schedule, Formatters.duration(stats.watchedMs), stringResource(R.string.stat_watched)),
        Triple(Icons.Outlined.BookmarkBorder, stats.momentCount.toString(), pluralStringResource(R.plurals.stat_moments, stats.momentCount)),
    )
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xFF161616), Color(0xFF2C2B2B))), RoundedCornerShape(22.dp),
        ).padding(horizontal = 8.dp, vertical = 20.dp),
    ) {
        val useTwo = maxWidth < 295.dp || LocalDensity.current.fontScale > 1.15f || metrics.any { it.second.length > 8 }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            metrics.chunked(if (useTwo) 2 else 4).forEach { group ->
                Row(Modifier.fillMaxWidth()) {
                    group.forEach { (icon, value, name) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
                            Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 9.dp))
                            Text(name.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.76f), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = LocalPalette.current.textPrimary,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
}

@Composable
private fun NavRow(title: String, body: String?, icon: ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = p.textPrimary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        val feedback = LocalFeedback.current
        Switch(checked = checked, onCheckedChange = { feedback.toggle(it); onChange(it) }, enabled = enabled)
    }
}

@Composable
private fun ThemePicker(selected: String, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        Palettes.appearances.forEach { palette ->
            val active = palette.key == selected
            val colors = when (palette) {
                Palettes.Light -> listOf(Color.White, Color(0xFFFBF7F4))
                Palettes.LiquidGlass -> listOf(Color(0xFF0E0E0F), Color(0xFF232323), Color(0xFFACA8A7))
                Palettes.Frost -> listOf(Color.White, Color(0xFFCBD4DF), Color(0xFFF0F5FA))
                else -> listOf(Color.Black, Color.Black)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .selectable(active, role = Role.RadioButton, onClick = {
                        if (!active) { feedback.select(); onSelect(palette.key) }
                    }).padding(vertical = 4.dp),
            ) {
                Box(Modifier.size(50.dp)
                    .border(if (active) 3.dp else 1.dp, if (active) p.textPrimary else p.hairline, CircleShape)
                    .padding(if (active) 5.dp else 2.dp).background(Brush.verticalGradient(colors), CircleShape))
                Text(palette.name, style = MaterialTheme.typography.labelMedium,
                    color = if (active) p.textPrimary else p.textSecondary, modifier = Modifier.padding(top = 5.dp))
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
                    ChoicePill(stringResource(m.labelRes()), s.controlMode == m) { viewModel.update { it.copy(controlMode = m) } }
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
