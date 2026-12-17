package com.parallax.player.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import com.parallax.core.audio.EqLevels
import com.parallax.player.R
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.playback.AudioEffects
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.AudioPanel(state: PlaybackUiState, settings: AppSettings, vm: PlayerViewModel) {
    val p = LocalPalette.current
    val fx by vm.controller.audioFx.collectAsStateWithLifecycle()
    PanelTitle(stringResource(R.string.panel_audio))
    Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
        if (state.audioTracks.isEmpty()) {
            Text(stringResource(R.string.panel_audio_none), color = p.textSecondary)
        } else {
            TrackList(state.audioTracks) { vm.selectTrack(C.TRACK_TYPE_AUDIO, it) }
        }

        // In-app processing.
        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.audio_mix), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Text(stringResource(R.string.audio_mix_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        var balance by remember(settings.stereoBalance) { mutableFloatStateOf(settings.stereoBalance) }
        Text(
            stringResource(R.string.audio_balance, balanceLabel(balance)),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 8.dp),
        )
        Slider(
            value = balance,
            valueRange = -1f..1f,
            onValueChange = { balance = if (abs(it) < 0.04f) 0f else it },
            onValueChangeFinished = { vm.updateSettings { s -> s.copy(stereoBalance = balance) } },
        )
        ToggleRow(stringResource(R.string.audio_mono), settings.stereoMono, detail = stringResource(R.string.audio_mono_detail)) { on ->
            vm.updateSettings { it.copy(stereoMono = on) }
        }
        ToggleRow(stringResource(R.string.audio_swap), settings.stereoSwap, enabled = !settings.stereoMono) { on ->
            vm.updateSettings { it.copy(stereoSwap = on) }
        }
        if (settings.stereoBalance != 0f || settings.stereoMono || settings.stereoSwap) {
            TextButton(onClick = { vm.updateSettings { it.copy(stereoBalance = 0f, stereoMono = false, stereoSwap = false) } }) {
                Text(stringResource(R.string.audio_mix_reset))
            }
        }

        // In-app sync and dynamics.
        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.audio_sync_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Text(
            when {
                settings.audioDelayMs > 0 -> stringResource(R.string.audio_delay_later, settings.audioDelayMs)
                settings.audioDelayMs < 0 -> stringResource(R.string.audio_delay_earlier, -settings.audioDelayMs)
                else -> stringResource(R.string.audio_delay_none)
            },
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-100, -10, 10, 100).forEach { step ->
                FilterChip(
                    selected = false,
                    onClick = {
                        vm.updateSettings { s ->
                            val max = com.parallax.core.audio.AudioDelay.MAX_MS
                            s.copy(audioDelayMs = (s.audioDelayMs + step).coerceIn(-max, max))
                        }
                    },
                    label = { Text(stringResource(if (step > 0) R.string.audio_delay_plus else R.string.audio_delay_minus, kotlin.math.abs(step))) },
                )
            }
            if (settings.audioDelayMs != 0) {
                FilterChip(selected = false, onClick = { vm.updateSettings { it.copy(audioDelayMs = 0) } }, label = { Text(stringResource(R.string.audio_delay_reset)) })
            }
        }
        Text(stringResource(R.string.audio_delay_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)

        Text(stringResource(R.string.audio_dynamics), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                com.parallax.core.audio.DynamicsMode.OFF to R.string.audio_dynamics_off,
                com.parallax.core.audio.DynamicsMode.LEVEL to R.string.audio_dynamics_level,
                com.parallax.core.audio.DynamicsMode.NIGHT to R.string.audio_dynamics_night,
            ).forEach { (mode, res) ->
                FilterChip(selected = settings.dynamicsMode == mode, onClick = { vm.updateSettings { it.copy(dynamicsMode = mode) } }, label = { Text(stringResource(res)) })
            }
        }
        Text(
            stringResource(
                when (settings.dynamicsMode) {
                    com.parallax.core.audio.DynamicsMode.OFF -> R.string.audio_dynamics_off_detail
                    com.parallax.core.audio.DynamicsMode.LEVEL -> R.string.audio_dynamics_level_detail
                    com.parallax.core.audio.DynamicsMode.NIGHT -> R.string.audio_dynamics_night_detail
                },
            ),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        )
        ToggleRow(stringResource(R.string.audio_voice_focus), settings.voiceFocus, detail = stringResource(R.string.audio_voice_focus_detail)) { on ->
            vm.updateSettings { it.copy(voiceFocus = on) }
        }

        // Live analysis of the processed sound.
        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.spectrum_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Text(stringResource(R.string.spectrum_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        com.parallax.player.ui.audio.SpectrumAnalyzer(vm.controller.audioTap, Modifier.padding(top = 8.dp))
        ToggleRow(stringResource(R.string.spectrum_over_video), settings.showSpectrum) { on ->
            vm.updateSettings { it.copy(showSpectrum = on) }
        }

        // Device effects.
        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.audio_eq), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Text(stringResource(R.string.audio_device_effect_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        if (!fx.eqAvailable) {
            Text(stringResource(R.string.audio_eq_unavailable), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, modifier = Modifier.padding(top = 8.dp))
        } else {
            ToggleRow(stringResource(R.string.audio_eq_on), settings.eqEnabled) { on -> vm.updateSettings { it.copy(eqEnabled = on) } }
            if (fx.presets.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    fx.presets.forEachIndexed { i, name ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                vm.controller.equalizerPresetLevels(i)?.let { levels ->
                                    vm.updateSettings { it.copy(eqEnabled = true, eqLevels = EqLevels.encode(levels)) }
                                }
                            },
                            label = { Text(name) },
                        )
                    }
                }
            }
            val levels = EqLevels.decode(settings.eqLevels, fx.bandHz.size, fx.minLevelMb, fx.maxLevelMb)
            fx.bandHz.forEachIndexed { band, hz ->
                var level by remember(levels[band]) { mutableFloatStateOf(levels[band].toFloat()) }
                Text(
                    stringResource(R.string.audio_eq_band, hzLabel(hz), "%+.1f".format(level / 100f)),
                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                )
                Slider(
                    value = level,
                    valueRange = fx.minLevelMb.toFloat()..fx.maxLevelMb.toFloat(),
                    enabled = settings.eqEnabled,
                    onValueChange = { level = it },
                    onValueChangeFinished = {
                        val next = levels.toMutableList().also { l -> l[band] = level.roundToInt() }
                        vm.updateSettings { it.copy(eqLevels = EqLevels.encode(next)) }
                    },
                )
            }
            TextButton(onClick = { vm.updateSettings { it.copy(eqLevels = "") } }, enabled = levels.any { it != 0 }) {
                Text(stringResource(R.string.audio_eq_flat))
            }
        }

        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.audio_loudness), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        if (!fx.loudnessAvailable) {
            Text(stringResource(R.string.audio_loudness_unavailable), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        } else {
            var gain by remember(settings.loudnessGainMb) {
                mutableFloatStateOf(settings.loudnessGainMb.coerceAtMost(AudioEffects.MAX_LOUDNESS_MB).toFloat())
            }
            Text(stringResource(R.string.audio_loudness_value, "%.1f".format(gain / 100f)), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            Slider(
                value = gain,
                valueRange = 0f..AudioEffects.MAX_LOUDNESS_MB.toFloat(),
                onValueChange = { gain = (it / 50f).roundToInt() * 50f },
                onValueChangeFinished = { vm.updateSettings { s -> s.copy(loudnessGainMb = gain.roundToInt()) } },
            )
            Text(stringResource(R.string.audio_loudness_warning), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }
}

@Composable
private fun balanceLabel(b: Float): String = when {
    b == 0f -> stringResource(R.string.audio_balance_centre)
    b < 0f -> stringResource(R.string.audio_balance_left, (-b * 100).roundToInt())
    else -> stringResource(R.string.audio_balance_right, (b * 100).roundToInt())
}

private fun hzLabel(hz: Int): String = if (hz >= 1000) "%.1f kHz".format(hz / 1000f).replace(".0 ", " ") else "$hz Hz"
