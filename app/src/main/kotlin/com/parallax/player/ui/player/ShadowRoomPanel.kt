package com.parallax.player.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import com.parallax.player.ui.components.glass.Button
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.MaterialTheme
import com.parallax.player.ui.components.glass.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.settings.AppSettings
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.ShadowDnd
import com.parallax.player.ui.theme.LocalPalette

private val END_AFTER = listOf(15, 30, 45, 60, 90)

/** Shadow Room settings, and the button that opens or closes a session. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.ShadowRoomPanel(state: PlaybackUiState, settings: AppSettings, vm: PlayerViewModel, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val session by vm.shadow.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(vm.shadowRoom.dndAccessGranted()) }
    LifecycleResumeEffect(Unit) {
        granted = vm.shadowRoom.dndAccessGranted()
        onPauseOrDispose { }
    }
    PanelTitle(stringResource(R.string.shadow_title))
    Text(stringResource(R.string.shadow_body), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    if (session == null) {
        Button(onClick = { vm.enterShadowRoom(); onDismiss() }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(stringResource(R.string.shadow_enter))
        }
    } else {
        OutlinedButton(onClick = { vm.leaveShadowRoom(); onDismiss() }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(stringResource(R.string.shadow_leave))
        }
    }

    Text(stringResource(R.string.shadow_darkness, (settings.shadowDarkness * 100).toInt()), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Slider(settings.shadowDarkness, { v -> vm.updateSettings { it.copy(shadowDarkness = v) } })
    ToggleRow(stringResource(R.string.shadow_dim), settings.shadowDimScreen, detail = stringResource(R.string.shadow_dim_detail)) { on ->
        vm.updateSettings { it.copy(shadowDimScreen = on) }
    }
    ToggleRow(stringResource(R.string.shadow_minimal), settings.shadowMinimal, detail = stringResource(R.string.shadow_minimal_detail)) { on ->
        vm.updateSettings { it.copy(shadowMinimal = on) }
    }

    Text(stringResource(R.string.shadow_dnd), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(ShadowDnd.OFF to R.string.shadow_dnd_off, ShadowDnd.PRIORITY to R.string.shadow_dnd_priority, ShadowDnd.ALARMS to R.string.shadow_dnd_alarms).forEach { (v, res) ->
            FilterChip(selected = settings.shadowDnd == v, onClick = { vm.updateSettings { it.copy(shadowDnd = v) } }, label = { Text(stringResource(res)) })
        }
    }
    if (settings.shadowDnd != ShadowDnd.OFF) {
        if (granted) {
            Text(stringResource(R.string.shadow_dnd_ready), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        } else {
            Text(stringResource(R.string.shadow_dnd_needs_access), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            OutlinedButton(onClick = { runCatching { context.startActivity(vm.shadowRoom.dndAccessIntent()) } }) {
                Text(stringResource(R.string.shadow_dnd_allow))
            }
        }
    }

    ToggleRow(stringResource(R.string.shadow_headphones), settings.shadowHeadphonesOnly, detail = stringResource(R.string.shadow_headphones_detail)) { on ->
        vm.updateSettings { it.copy(shadowHeadphonesOnly = on) }
    }

    Text(stringResource(R.string.shadow_end_after), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = state.sleepAtMs == null, onClick = { vm.controller.setSleepTimer(null) }, label = { Text(stringResource(R.string.shadow_end_off)) })
        END_AFTER.forEach { m ->
            FilterChip(selected = false, onClick = { vm.controller.setSleepTimer(m) }, label = { Text(stringResource(R.string.shadow_minutes, m)) })
        }
    }
    state.sleepAtMs?.let { at ->
        Text(
            stringResource(R.string.shadow_end_at, Formatters.duration((at - System.currentTimeMillis()).coerceAtLeast(0))),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        )
    }
    Text(stringResource(R.string.shadow_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 8.dp))
}
