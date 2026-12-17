package com.parallax.player.ui.player

import com.parallax.player.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.parallax.player.ui.components.glass.AlertDialog
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.parallax.player.ui.components.glass.InputChip
import androidx.compose.material3.MaterialTheme
import com.parallax.player.ui.components.glass.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.visual.ColorAssist
import com.parallax.core.visual.ColorMode
import com.parallax.core.visual.VisualAdjustments
import com.parallax.player.R
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.ui.theme.LocalPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.PicturePanel(state: PlaybackUiState, vm: PlayerViewModel) {
    val p = LocalPalette.current
    val a = state.picture
    val presets by vm.picturePresets.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    val c = vm.controller

    PanelTitle(stringResource(R.string.panel_picture))
    Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.picture_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)

        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .background(if (state.pictureCompare) p.accent.copy(alpha = 0.25f) else p.hairline, RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            c.setPictureCompare(true)
                            try { tryAwaitRelease() } finally { c.setPictureCompare(false) }
                        })
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (state.pictureCompare) R.string.picture_comparing else R.string.picture_hold_compare),
                    color = p.textPrimary, style = MaterialTheme.typography.labelLarge,
                )
            }
            TextButton(onClick = { c.setPicture(VisualAdjustments()) }, enabled = !a.isNeutral) {
                Text(stringResource(R.string.picture_reset_all))
            }
        }
        if (a.hasGamma) {
            Text(stringResource(R.string.picture_compare_gamma_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        if (state.videoId != null) {
            ToggleRow(
                stringResource(R.string.picture_this_video),
                state.pictureRemembered,
                detail = stringResource(R.string.picture_this_video_detail),
            ) { c.setPictureRemembered(it) }
        }

        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.picture_presets), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            presets.forEach { preset ->
                InputChip(
                    selected = preset.adjustments == a,
                    onClick = { c.setPicture(preset.adjustments) },
                    label = { Text(preset.name) },
                    trailingIcon = {
                        Icon(
                            AppIcons.Close,
                            stringResource(R.string.picture_preset_delete, preset.name),
                            Modifier.size(18.dp).pointerInput(preset.name) { detectTapGestures { vm.deletePicturePreset(preset.name) } },
                        )
                    },
                )
            }
            TextButton(onClick = { naming = true }, enabled = !a.isNeutral) { Text(stringResource(R.string.picture_preset_save)) }
        }
        if (presets.isEmpty()) {
            Text(stringResource(R.string.picture_presets_empty), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }

        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.picture_light), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        AdjustSlider(stringResource(R.string.picture_brightness), a.brightness, -1f..1f, 0f, ::percent, c) { a.copy(brightness = it) }
        AdjustSlider(stringResource(R.string.picture_contrast), a.contrast, -1f..1f, 0f, ::percent, c) { a.copy(contrast = it) }
        AdjustSlider(stringResource(R.string.picture_exposure), a.exposure, -2f..2f, 0f, ::stops, c) { a.copy(exposure = it) }
        AdjustSlider(stringResource(R.string.picture_gamma), a.gamma, 0.5f..2f, 1f, ::plain, c, live = false) { a.copy(gamma = it) }

        Text(stringResource(R.string.picture_colour), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        AdjustSlider(stringResource(R.string.picture_saturation), a.saturation, -1f..1f, 0f, ::percent, c) { a.copy(saturation = it) }
        AdjustSlider(stringResource(R.string.picture_hue), a.hue, -180f..180f, 0f, ::degrees, c) { a.copy(hue = it) }
        AdjustSlider(stringResource(R.string.picture_temperature), a.temperature, -1f..1f, 0f, ::percent, c) { a.copy(temperature = it) }
        AdjustSlider(stringResource(R.string.picture_tint), a.tint, -1f..1f, 0f, ::percent, c) { a.copy(tint = it) }
        AdjustSlider(stringResource(R.string.picture_blue_light), a.blueLight, 0f..1f, 0f, ::percent, c) { a.copy(blueLight = it) }
        ToggleRow(stringResource(R.string.picture_night), a.night, detail = stringResource(R.string.picture_night_detail)) {
            c.setPicture(a.copy(night = it))
        }

        Text(stringResource(R.string.picture_look), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ColorMode.entries.forEach { m ->
                FilterChip(selected = a.mode == m, onClick = { c.setPicture(a.copy(mode = m)) }, label = { Text(stringResource(m.labelRes())) })
            }
        }
        Text(stringResource(R.string.picture_assist), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ColorAssist.entries.forEach { m ->
                FilterChip(selected = a.assist == m, onClick = { c.setPicture(a.copy(assist = m)) }, label = { Text(stringResource(m.labelRes())) })
            }
        }
        Text(stringResource(R.string.picture_assist_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)

        Text(stringResource(R.string.picture_orientation), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        ToggleRow(stringResource(R.string.picture_flip_h), a.flipHorizontal) { c.setPicture(a.copy(flipHorizontal = it)) }
        ToggleRow(stringResource(R.string.picture_flip_v), a.flipVertical) { c.setPicture(a.copy(flipVertical = it)) }
    }

    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text(stringResource(R.string.picture_preset_save)) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true, label = { Text(stringResource(R.string.picture_preset_name)) })
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { vm.savePicturePreset(name, a); naming = false }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/**
 * One adjustment. With [live] the picture follows the thumb while dragging; otherwise (gamma,
 * which rebuilds the effect chain) it changes when the thumb is let go.
 */
@Composable
private fun AdjustSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    neutral: Float,
    format: (Float) -> String,
    controller: com.parallax.player.playback.PlayerController,
    live: Boolean = true,
    build: (Float) -> VisualAdjustments,
) {
    val p = LocalPalette.current
    var v by remember(value) { mutableFloatStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label  ${format(v)}", style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.weight(1f))
        if (v != neutral) {
            IconButton(onClick = { v = neutral; controller.setPicture(build(neutral)) }, modifier = Modifier.size(32.dp)) {
                Icon(AppIcons.RestartAlt, stringResource(R.string.picture_reset_one, label), tint = p.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
    Slider(
        value = v,
        valueRange = range,
        onValueChange = {
            v = it
            if (live) controller.setPicture(build(it), persist = false)
        },
        onValueChangeFinished = { controller.setPicture(build(v)) },
    )
}

private fun percent(v: Float) = "${(v * 100).roundToInt()}"
private fun stops(v: Float) = "%+.1f".format(v)
private fun plain(v: Float) = "%.2f".format(v)
private fun degrees(v: Float) = "${v.roundToInt()}°"

private fun ColorMode.labelRes() = when (this) {
    ColorMode.NORMAL -> R.string.picture_mode_normal
    ColorMode.GRAYSCALE -> R.string.picture_mode_grayscale
    ColorMode.SEPIA -> R.string.picture_mode_sepia
    ColorMode.NEGATIVE -> R.string.picture_mode_negative
}

private fun ColorAssist.labelRes() = when (this) {
    ColorAssist.NONE -> R.string.picture_assist_none
    ColorAssist.PROTANOPIA -> R.string.picture_assist_protan
    ColorAssist.DEUTERANOPIA -> R.string.picture_assist_deutan
    ColorAssist.TRITANOPIA -> R.string.picture_assist_tritan
}
