package com.parallax.player.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.parallax.player.ui.components.glass.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.player.R
import com.parallax.player.ui.theme.LocalPalette

/** Frame-rate corrections for subtitles timed for another release of the same video. */
private val SPEED_FIXES = listOf(
    1.0 to R.string.sublab_speed_none,
    23.976 / 25.0 to R.string.sublab_speed_25_to_23976,
    25.0 / 23.976 to R.string.sublab_speed_23976_to_25,
    24.0 / 25.0 to R.string.sublab_speed_25_to_24,
    25.0 / 24.0 to R.string.sublab_speed_24_to_25,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubtitleLabSection(dialogue: DialogueState, vm: PlayerViewModel, onLoadSecondary: () -> Unit, onExport: () -> Unit) {
    val p = LocalPalette.current
    val lab by vm.lab.collectAsStateWithLifecycle()
    val hasFile = dialogue.fileName != null && dialogue.error == null

    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
    Text(stringResource(R.string.sublab_timing), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    if (!hasFile) {
        Text(stringResource(R.string.sublab_needs_file), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    } else {
        Text(
            stringResource(R.string.sublab_delay, "%+.1f".format(lab.delayMs / 1000f)),
            style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.padding(top = 4.dp),
        )
        Text(stringResource(R.string.sublab_delay_hint), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-1000L, -100L, 100L, 1000L).forEach { step ->
                OutlinedButton(onClick = { vm.setSubtitleDelay(lab.delayMs + step) }) {
                    Text("%+.1f".format(step / 1000f))
                }
            }
            if (lab.delayMs != 0L) TextButton(onClick = { vm.setSubtitleDelay(0) }) { Text(stringResource(R.string.sublab_reset)) }
        }
        Text(stringResource(R.string.sublab_speed), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SPEED_FIXES.forEach { (factor, label) ->
                FilterChip(selected = lab.speedFactor == factor, onClick = { vm.setSubtitleSpeed(factor) }, label = { Text(stringResource(label)) })
            }
        }
        if (lab.adjusted) {
            TextButton(onClick = onExport) { Text(stringResource(R.string.sublab_export)) }
            Text(stringResource(R.string.sublab_export_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }

    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
    Text(stringResource(R.string.sublab_second), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    Text(stringResource(R.string.sublab_second_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            lab.secondaryName ?: stringResource(R.string.sublab_second_none),
            style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.weight(1f),
        )
        if (lab.secondaryCues.isNotEmpty()) TextButton(onClick = vm::clearSecondarySubtitle) { Text(stringResource(R.string.sublab_second_remove)) }
        TextButton(onClick = onLoadSecondary) { Text(stringResource(R.string.sublab_second_load)) }
    }
    lab.secondaryError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.danger) }

    HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 8.dp))
    Text(stringResource(R.string.sublab_practice), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
    ToggleRow(stringResource(R.string.sublab_pause_each), lab.pauseAtLineEnd, detail = stringResource(R.string.sublab_pause_each_detail)) {
        vm.setPauseAtLineEnd(it)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = vm::repeatLine) { Text(stringResource(R.string.sublab_repeat)) }
        OutlinedButton(onClick = vm::copyLine) { Text(stringResource(R.string.sublab_copy)) }
    }
}
