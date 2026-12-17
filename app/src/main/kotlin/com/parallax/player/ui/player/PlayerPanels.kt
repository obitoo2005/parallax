package com.parallax.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import com.parallax.core.format.Formatters
import com.parallax.core.subtitle.SubtitleTools
import com.parallax.player.R
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.data.settings.ControlMode
import com.parallax.player.data.settings.VideoSurfaceKind
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.TrackOption
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)
private val SLEEP_MINUTES = listOf(10, 15, 30, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerPanelSheet(
    panel: PlayerPanel,
    state: PlaybackUiState,
    settings: AppSettings,
    dialogue: DialogueState,
    viewModel: PlayerViewModel,
    onLoadSubtitle: () -> Unit,
    onLoadSecondary: () -> Unit,
    onExport: () -> Unit,
    onOpenPanel: (PlayerPanel) -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onMoment: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = p.surface,
        contentColor = p.textPrimary,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        // Track lists, queue and subtitle tools own their scroll. Keep the other panels usable
        // in landscape and at large system font sizes instead of clipping off their final actions.
        val scroll = when (panel) {
            PlayerPanel.MORE, PlayerPanel.SPEED, PlayerPanel.SLEEP, PlayerPanel.XRAY, PlayerPanel.SHADOW ->
                Modifier.verticalScroll(rememberScrollState())
            else -> Modifier
        }
        Column(Modifier.fillMaxWidth().then(scroll).padding(horizontal = 22.dp).padding(bottom = 24.dp)) {
            when (panel) {
                PlayerPanel.AUDIO -> AudioPanel(state, settings, viewModel)
                PlayerPanel.SUBTITLES -> SubtitlePanel(state, settings, dialogue, viewModel, onLoadSubtitle, onOpenPanel, onLoadSecondary, onExport)
                PlayerPanel.SPEED -> SpeedPanel(state, viewModel)
                PlayerPanel.SLEEP -> SleepPanel(state, viewModel, onDismiss)
                PlayerPanel.MORE -> MorePanel(state, settings, viewModel, onOpenPanel, onRotate, onPip, onMoment)
                PlayerPanel.DIALOGUE -> DialoguePanel(state, dialogue, viewModel)
                PlayerPanel.QUEUE -> QueuePanel(state, viewModel)
                PlayerPanel.XRAY -> XRayPanel(state, viewModel)
                PlayerPanel.PICTURE -> PicturePanel(state, viewModel)
                PlayerPanel.SHADOW -> ShadowRoomPanel(state, settings, viewModel, onDismiss)
                PlayerPanel.NONE, PlayerPanel.PLAYLIST, PlayerPanel.SCOPE, PlayerPanel.LENS -> Unit
            }
        }
    }
}

@Composable
internal fun PanelTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        color = LocalPalette.current.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

@Composable
internal fun OptionRow(label: String, selected: Boolean, enabled: Boolean = true, detail: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (enabled) p.textPrimary else p.textSecondary)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = p.accent)
    }
}

@Composable
internal fun ToggleRow(label: String, checked: Boolean, detail: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
internal fun TrackList(options: List<TrackOption>, onSelect: (TrackOption) -> Unit) {
    options.forEach { o ->
        OptionRow(
            label = o.label,
            selected = o.selected,
            enabled = o.supported,
            detail = if (!o.supported) stringResource(R.string.track_unsupported) else null,
        ) { onSelect(o) }
    }
}

@Composable
private fun ColumnScope.SubtitlePanel(
    state: PlaybackUiState,
    settings: AppSettings,
    dialogue: DialogueState,
    vm: PlayerViewModel,
    onLoad: () -> Unit,
    onOpenPanel: (PlayerPanel) -> Unit,
    onLoadSecondary: () -> Unit,
    onExport: () -> Unit,
) {
    val p = LocalPalette.current
    PanelTitle(stringResource(R.string.panel_subtitles))
    Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
    OptionRow(stringResource(R.string.subtitles_off), selected = state.textDisabled || state.textTracks.none { it.selected }) {
        vm.selectTrack(C.TRACK_TYPE_TEXT, null)
    }
    TrackList(state.textTracks) { vm.selectTrack(C.TRACK_TYPE_TEXT, it) }
    TextButton(onClick = onLoad) { Text(stringResource(R.string.subtitles_load_file)) }
    if (dialogue.cues.isNotEmpty()) {
        TextButton(onClick = { onOpenPanel(PlayerPanel.DIALOGUE) }) {
            Text(stringResource(R.string.subtitles_open_navigator, dialogue.cues.size))
        }
    }
    dialogue.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.danger) }
    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
    Text(stringResource(R.string.subtitles_style), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    val style = settings.subtitleStyle
    var size by remember(style.sizeSp) { mutableFloatStateOf(style.sizeSp) }
    Text(stringResource(R.string.subtitles_size, size.toInt()), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    Slider(
        value = size, onValueChange = { size = it }, valueRange = 12f..40f,
        onValueChangeFinished = { vm.updateSettings { s -> s.copy(subtitleStyle = s.subtitleStyle.copy(sizeSp = size)) } },
    )
    var bg by remember(style.backgroundOpacity) { mutableFloatStateOf(style.backgroundOpacity) }
    Text(stringResource(R.string.subtitles_background, (bg * 100).toInt()), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    Slider(
        value = bg, onValueChange = { bg = it }, valueRange = 0f..1f,
        onValueChangeFinished = { vm.updateSettings { s -> s.copy(subtitleStyle = s.subtitleStyle.copy(backgroundOpacity = bg)) } },
    )
    ToggleRow(stringResource(R.string.subtitles_bold), style.bold) { b -> vm.updateSettings { s -> s.copy(subtitleStyle = s.subtitleStyle.copy(bold = b)) } }
    ToggleRow(stringResource(R.string.subtitles_outline), style.outline) { o -> vm.updateSettings { s -> s.copy(subtitleStyle = s.subtitleStyle.copy(outline = o)) } }
    SubtitleLabSection(dialogue, vm, onLoadSecondary, onExport)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SpeedPanel(state: PlaybackUiState, vm: PlayerViewModel) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    PanelTitle(stringResource(R.string.panel_speed))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SPEEDS.forEach { s ->
            FilterChip(selected = state.speed == s, onClick = { feedback.select(); vm.controller.setSpeed(s) }, label = { Text("${s}×") })
        }
    }
    var fine by remember(state.speed) { mutableFloatStateOf(state.speed) }
    Text(stringResource(R.string.speed_fine, "%.2f".format(fine)), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 12.dp))
    Slider(value = fine, onValueChange = { fine = (it * 20).toInt() / 20f }, valueRange = 0.25f..4f, onValueChangeFinished = { feedback.select(); vm.controller.setSpeed(fine) })
    if (state.videoId != null) {
        TextButton(onClick = { vm.controller.setSpeed(state.speed, rememberForVideo = true) }) {
            Text(stringResource(R.string.speed_remember))
        }
        Text(stringResource(R.string.speed_remember_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }
}

@Composable
private fun ColumnScope.SleepPanel(state: PlaybackUiState, vm: PlayerViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    PanelTitle(stringResource(R.string.panel_sleep))
    state.sleepAtMs?.let { at ->
        val left = (at - System.currentTimeMillis()).coerceAtLeast(0)
        Text(stringResource(R.string.sleep_remaining, Formatters.duration(left)), color = p.accent, style = MaterialTheme.typography.bodyMedium)
    }
    SLEEP_MINUTES.forEach { m ->
        OptionRow(stringResource(R.string.sleep_minutes, m), selected = false) { vm.controller.setSleepTimer(m); onDismiss() }
    }
    OptionRow(stringResource(R.string.sleep_end_of_video), selected = state.sleepAfterCurrent) {
        vm.controller.setSleepAfterCurrent(!state.sleepAfterCurrent); onDismiss()
    }
    if (state.sleepAtMs != null || state.sleepAfterCurrent) {
        OptionRow(stringResource(R.string.sleep_off), selected = false) {
            vm.controller.setSleepTimer(null); vm.controller.setSleepAfterCurrent(false); onDismiss()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.MorePanel(
    state: PlaybackUiState,
    settings: AppSettings,
    vm: PlayerViewModel,
    onOpenPanel: (PlayerPanel) -> Unit,
    onRotate: () -> Unit,
    onPip: () -> Unit,
    onMoment: () -> Unit,
) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    PanelTitle(if (state.title.isBlank()) stringResource(R.string.panel_more) else state.title)
    Row(
        Modifier.fillMaxWidth().background(p.surfaceRaised, RoundedCornerShape(24.dp)),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        IconButton(onClick = { feedback.select(); vm.controller.previous() }) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.cd_previous))
        }
        IconButton(onClick = { feedback.select(); onRotate() }) {
            Icon(Icons.Outlined.ScreenRotation, stringResource(R.string.cd_rotate))
        }
        IconButton(onClick = { feedback.select(); onMoment() }) {
            Icon(Icons.Outlined.BookmarkAdd, stringResource(R.string.cd_save_moment))
        }
        IconButton(onClick = { feedback.select(); onPip() }) {
            Icon(Icons.Outlined.PictureInPictureAlt, stringResource(R.string.cd_pip))
        }
        IconButton(onClick = { feedback.select(); vm.controller.next() }, enabled = state.hasNext) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.cd_next))
        }
    }
    if (settings.controlMode == ControlMode.MINIMAL) {
        OptionRow(stringResource(R.string.cd_audio), false) { onOpenPanel(PlayerPanel.AUDIO) }
        OptionRow(stringResource(R.string.cd_subtitles), false) { onOpenPanel(PlayerPanel.SUBTITLES) }
        OptionRow(stringResource(R.string.cd_speed), false, detail = "${state.speed}×") { onOpenPanel(PlayerPanel.SPEED) }
    }
    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 16.dp))
    Text(stringResource(R.string.more_control_mode), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ControlMode.entries.forEach { m ->
            FilterChip(
                selected = settings.controlMode == m,
                onClick = { feedback.select(); vm.updateSettings { it.copy(controlMode = m) } },
                label = { Text(stringResource(m.labelRes())) },
            )
        }
    }
    OptionRow(
        stringResource(R.string.more_repeat),
        selected = false,
        detail = stringResource(
            when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> R.string.repeat_one
                Player.REPEAT_MODE_ALL -> R.string.repeat_all
                else -> R.string.repeat_off
            },
        ),
    ) { vm.controller.cycleRepeat() }
    ToggleRow(stringResource(R.string.more_shuffle), state.shuffle) { vm.controller.toggleShuffle() }
    if (state.videoId != null) {
        OptionRow(
            stringResource(R.string.playlist_add_title), selected = false,
            detail = stringResource(if (state.abStartMs != null && state.abEndMs != null) R.string.playlist_add_detail_range else R.string.playlist_add_detail_whole),
        ) { onOpenPanel(PlayerPanel.PLAYLIST) }
    }
    OptionRow(stringResource(R.string.more_sleep), selected = state.sleepAtMs != null || state.sleepAfterCurrent) { onOpenPanel(PlayerPanel.SLEEP) }
    OptionRow(
        stringResource(R.string.more_ab),
        selected = state.abStartMs != null,
        detail = when {
            state.abStartMs == null -> stringResource(R.string.ab_hint_a)
            state.abEndMs == null -> stringResource(R.string.ab_hint_b, Formatters.duration(state.abStartMs))
            else -> stringResource(R.string.ab_active, Formatters.duration(state.abStartMs), Formatters.duration(state.abEndMs))
        },
    ) { if (state.abStartMs != null && state.abEndMs != null) vm.controller.clearAb() else vm.controller.setAbPoint() }
    if (state.queueSize > 1) {
        OptionRow(stringResource(R.string.more_queue, state.queueIndex + 1, state.queueSize), selected = false) { onOpenPanel(PlayerPanel.QUEUE) }
    }
    OptionRow(
        stringResource(R.string.more_picture),
        selected = !state.picture.isNeutral,
        detail = stringResource(R.string.more_picture_detail),
    ) { onOpenPanel(PlayerPanel.PICTURE) }
    OptionRow(stringResource(R.string.more_xray), selected = false, detail = stringResource(R.string.more_xray_detail)) { onOpenPanel(PlayerPanel.XRAY) }
    OptionRow(stringResource(R.string.shadow_title), selected = vm.shadow.collectAsStateWithLifecycle().value != null, detail = stringResource(R.string.shadow_more_detail)) { onOpenPanel(PlayerPanel.SHADOW) }
    if (state.uri != null && state.uri?.scheme != com.parallax.player.vault.VAULT_SCHEME) {
        OptionRow(stringResource(R.string.scope_title), selected = false, detail = stringResource(R.string.scope_more_detail)) { onOpenPanel(PlayerPanel.SCOPE) }
        OptionRow(stringResource(R.string.focus_title), selected = false, detail = stringResource(R.string.focus_more_detail)) { onOpenPanel(PlayerPanel.LENS) }
    }
    ToggleRow(
        stringResource(R.string.more_ambient),
        settings.ambientLight,
        detail = if (settings.surfaceKind == VideoSurfaceKind.TEXTURE) stringResource(R.string.more_ambient_detail)
        else stringResource(R.string.more_ambient_needs_texture),
        enabled = settings.surfaceKind == VideoSurfaceKind.TEXTURE,
    ) { on -> vm.updateSettings { it.copy(ambientLight = on) } }
}

@Composable
private fun ColumnScope.DialoguePanel(state: PlaybackUiState, dialogue: DialogueState, vm: PlayerViewModel) {
    val p = LocalPalette.current
    PanelTitle(stringResource(R.string.panel_dialogue))
    dialogue.fileName?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.textSecondary) }
    var query by remember { mutableStateOf("") }
    OutlinedTextField(
        query, { query = it },
        placeholder = { Text(stringResource(R.string.dialogue_search)) },
        singleLine = true,
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.cd_clear)) } },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { SubtitleTools.previousIndex(dialogue.cues, vm.controller.positionNow())?.let { vm.controller.seekTo(dialogue.cues[it].startMs) } }) {
            Text(stringResource(R.string.dialogue_previous))
        }
        TextButton(onClick = { SubtitleTools.nextIndex(dialogue.cues, vm.controller.positionNow())?.let { vm.controller.seekTo(dialogue.cues[it].startMs) } }) {
            Text(stringResource(R.string.dialogue_next))
        }
    }
    val cues = if (query.isBlank()) dialogue.cues else SubtitleTools.search(dialogue.cues, query)
    val prog by vm.progress.collectAsStateWithLifecycle()
    val active = SubtitleTools.activeIndex(dialogue.cues, prog.positionMs)?.let { dialogue.cues[it] }
    val list = rememberLazyListState()
    LaunchedEffect(active?.index, query) {
        if (query.isBlank() && active != null) {
            val i = cues.indexOf(active)
            if (i >= 0) list.animateScrollToItem((i - 2).coerceAtLeast(0))
        }
    }
    if (cues.isEmpty()) {
        Text(stringResource(R.string.dialogue_no_results), color = p.textSecondary, modifier = Modifier.padding(vertical = 16.dp))
    }
    LazyColumn(state = list, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
        itemsIndexed(cues, key = { _, c -> c.index }) { _, cue ->
            val isActive = cue == active
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (isActive) p.accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { vm.controller.seekTo(cue.startMs) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
                Text(Formatters.duration(cue.startMs), style = HudNumerals, color = p.accent, modifier = Modifier.padding(end = 12.dp))
                Text(cue.text, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
            }
        }
    }
}

@Composable
private fun ColumnScope.QueuePanel(state: PlaybackUiState, vm: PlayerViewModel) {
    val p = LocalPalette.current
    PanelTitle(stringResource(R.string.panel_queue))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
        itemsIndexed(state.queueTitles) { i, title ->
            Row(
                Modifier.fillMaxWidth().clickable { vm.controller.skipToQueueIndex(i) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", style = HudNumerals, color = if (i == state.queueIndex) p.accent else p.textSecondary, modifier = Modifier.padding(end = 12.dp))
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (i == state.queueIndex) p.accent else p.textPrimary,
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                )
                if (i != state.queueIndex) {
                    IconButton(onClick = { vm.controller.removeFromQueue(i) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.cd_remove_from_queue), tint = p.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.XRayPanel(state: PlaybackUiState, vm: PlayerViewModel) {
    val p = LocalPalette.current
    val prog by vm.progress.collectAsStateWithLifecycle()
    val unknown = stringResource(R.string.value_unknown)
    PanelTitle(stringResource(R.string.panel_xray))
    val d = state.decoder
    @Composable
    fun line(label: String, value: String) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(label, color = p.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.45f))
            Text(value, color = p.textPrimary, style = HudNumerals, modifier = Modifier.weight(0.55f))
        }
    }
    line(stringResource(R.string.xray_resolution), if (state.videoWidth > 0) "${state.videoWidth} × ${state.videoHeight}" else unknown)
    line(stringResource(R.string.xray_frame_rate), Formatters.frameRate(state.frameRate, unknown))
    line(stringResource(R.string.xray_codecs), d.codecs ?: unknown)
    line(stringResource(R.string.xray_bitrate), Formatters.bitrate(d.bitrate, unknown))
    line(stringResource(R.string.xray_video_decoder), d.decoderName ?: unknown)
    line(stringResource(R.string.xray_audio_decoder), d.audioDecoderName ?: unknown)
    line(stringResource(R.string.xray_rendered), prog.renderedFrames.toString())
    line(stringResource(R.string.xray_dropped), prog.droppedFrames.toString())
    line(stringResource(R.string.xray_skipped), prog.skippedFrames.toString())
    line(stringResource(R.string.xray_buffer), Formatters.duration((prog.bufferedMs - prog.positionMs).coerceAtLeast(0)))
    Text(stringResource(R.string.xray_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 8.dp))
}

fun ControlMode.labelRes(): Int = when (this) {
    ControlMode.STANDARD -> R.string.control_standard
    ControlMode.MINIMAL -> R.string.control_minimal
    ControlMode.CINEMA -> R.string.control_cinema
    ControlMode.PRECISION -> R.string.control_precision
}
