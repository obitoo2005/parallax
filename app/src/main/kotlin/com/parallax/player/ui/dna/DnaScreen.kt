package com.parallax.player.ui.dna

import com.parallax.player.ui.theme.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.parallax.player.ui.components.glass.AlertDialog
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.parallax.player.ui.components.glass.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.model.Orientation
import com.parallax.player.R
import com.parallax.player.data.db.DnaMatchType
import com.parallax.player.data.db.DnaRuleEntity
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun DnaScreen(onBack: () -> Unit, viewModel: DnaViewModel = hiltViewModel()) {
    val p = LocalPalette.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DnaRuleEntity?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            com.parallax.player.ui.components.glass.GlassBackButton(onBack)
            Text(stringResource(R.string.dna_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = { editing = newRule() }) { Icon(AppIcons.Add, stringResource(R.string.dna_add), tint = p.textPrimary) }
        }
        when {
            !state.loaded -> LoadingState()
            state.rows.isEmpty() -> MessageState(
                icon = AppIcons.Tune,
                title = stringResource(R.string.dna_empty_title),
                body = stringResource(R.string.dna_empty_body),
                primaryLabel = stringResource(R.string.dna_add),
                onPrimary = { editing = newRule() },
            )
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Text(stringResource(R.string.dna_order_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary) }
                items(state.rows, key = { it.entity.id }) { row ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).clickable { editing = row.entity }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(matchLabel(row.entity), style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
                            Text(effectLabel(row.entity), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                            Text(
                                if (row.readable) pluralStringResource(R.plurals.dna_matching, row.matching, row.matching) else stringResource(R.string.dna_unreadable),
                                style = MaterialTheme.typography.labelSmall, color = if (row.readable) p.textSecondary else p.danger,
                            )
                        }
                        Switch(checked = row.entity.enabled, onCheckedChange = { viewModel.setEnabled(row.entity, it) })
                        IconButton(onClick = { viewModel.delete(row.entity) }) { Icon(AppIcons.Delete, stringResource(R.string.dna_delete), tint = p.textPrimary) }
                    }
                }
            }
        }
    }
    editing?.let { e -> RuleDialog(e, state.folders, onDismiss = { editing = null }, onSave = { viewModel.save(it); editing = null }) }
}

private fun newRule() = DnaRuleEntity(matchType = DnaMatchType.FOLDER, matchValue = "", createdAtMs = System.currentTimeMillis())

@Composable
private fun matchLabel(e: DnaRuleEntity): String = when (e.matchType) {
    DnaMatchType.FOLDER -> stringResource(R.string.dna_match_folder_value, e.matchValue)
    DnaMatchType.ORIENTATION -> stringResource(
        if (e.matchValue == Orientation.PORTRAIT.name) R.string.dna_match_portrait else R.string.dna_match_landscape,
    )
    DnaMatchType.LONGER_THAN -> stringResource(R.string.dna_match_longer_value, (e.matchValue.toLongOrNull() ?: 0) / 60_000)
    DnaMatchType.SHORTER_THAN -> stringResource(R.string.dna_match_shorter_value, (e.matchValue.toLongOrNull() ?: 0) / 60_000)
    else -> stringResource(R.string.dna_match_name_value, e.matchValue)
}

@Composable
private fun effectLabel(e: DnaRuleEntity): String {
    val parts = listOfNotNull(
        e.speed?.let { stringResource(R.string.dna_effect_speed, it.toString()) },
        e.subtitlesOn?.let { stringResource(if (it) R.string.dna_effect_subs_on else R.string.dna_effect_subs_off) },
        e.skipSilence?.takeIf { it }?.let { stringResource(R.string.dna_effect_skip_silence) },
        e.portraitLock?.let { stringResource(if (it) R.string.dna_effect_portrait else R.string.dna_effect_landscape) },
    )
    return if (parts.isEmpty()) stringResource(R.string.dna_effect_none) else parts.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(initial: DnaRuleEntity, folders: List<String>, onDismiss: () -> Unit, onSave: (DnaRuleEntity) -> Unit) {
    val p = LocalPalette.current
    var r by remember(initial) { mutableStateOf(initial) }
    var minutes by remember(initial) {
        mutableStateOf(if (initial.matchType == DnaMatchType.LONGER_THAN || initial.matchType == DnaMatchType.SHORTER_THAN) ((initial.matchValue.toLongOrNull() ?: 0) / 60_000).toString() else "10")
    }
    val valid = when (r.matchType) {
        DnaMatchType.LONGER_THAN, DnaMatchType.SHORTER_THAN -> (minutes.toLongOrNull() ?: 0) > 0
        DnaMatchType.ORIENTATION -> r.matchValue == Orientation.PORTRAIT.name || r.matchValue == Orientation.LANDSCAPE.name
        else -> r.matchValue.isNotBlank()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.dna_add else R.string.dna_edit)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.dna_applies_to), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        DnaMatchType.FOLDER to R.string.dna_match_folder, DnaMatchType.ORIENTATION to R.string.dna_match_orientation,
                        DnaMatchType.LONGER_THAN to R.string.dna_match_longer, DnaMatchType.SHORTER_THAN to R.string.dna_match_shorter,
                        DnaMatchType.NAME_CONTAINS to R.string.dna_match_name,
                    ).forEach { (type, label) ->
                        FilterChip(r.matchType == type, {
                            r = r.copy(matchType = type, matchValue = if (type == DnaMatchType.ORIENTATION) Orientation.PORTRAIT.name else "")
                        }, label = { Text(stringResource(label)) })
                    }
                }
                when (r.matchType) {
                    DnaMatchType.FOLDER -> if (folders.isEmpty()) {
                        Text(stringResource(R.string.dna_no_folders), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    } else Row(
                        // One sideways-scrolling line, so a phone with many folders doesn't push the rest of the rule off screen.
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        folders.forEach { f -> FilterChip(r.matchValue == f, { r = r.copy(matchValue = f) }, label = { Text(f, maxLines = 1, softWrap = false) }) }
                    }
                    DnaMatchType.ORIENTATION -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(Orientation.PORTRAIT to R.string.qq_portrait, Orientation.LANDSCAPE to R.string.qq_landscape).forEach { (o, label) ->
                            FilterChip(r.matchValue == o.name, { r = r.copy(matchValue = o.name) }, label = { Text(stringResource(label)) })
                        }
                    }
                    DnaMatchType.LONGER_THAN, DnaMatchType.SHORTER_THAN -> OutlinedTextField(
                        minutes, { minutes = it.filter(Char::isDigit).take(4) }, singleLine = true,
                        label = { Text(stringResource(R.string.dna_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    else -> OutlinedTextField(r.matchValue, { r = r.copy(matchValue = it) }, singleLine = true, label = { Text(stringResource(R.string.dna_name_hint)) })
                }
                Text(stringResource(R.string.dna_speed), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { sp ->
                        FilterChip(r.speed == sp, { r = r.copy(speed = sp) }, label = { Text(sp?.let { "$it×" } ?: stringResource(R.string.dna_no_change)) })
                    }
                }
                Text(stringResource(R.string.dna_subtitles), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                TriChips(r.subtitlesOn, R.string.dna_on, R.string.dna_off) { r = r.copy(subtitlesOn = it) }
                Text(stringResource(R.string.dna_skip_silence), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                TriChips(r.skipSilence, R.string.dna_on, R.string.dna_off) { r = r.copy(skipSilence = it) }
                Text(stringResource(R.string.dna_skip_silence_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                Text(stringResource(R.string.dna_orientation), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                TriChips(r.portraitLock, R.string.qq_portrait, R.string.qq_landscape) { r = r.copy(portraitLock = it) }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val value = when (r.matchType) {
                    DnaMatchType.LONGER_THAN, DnaMatchType.SHORTER_THAN -> ((minutes.toLongOrNull() ?: 0) * 60_000).toString()
                    else -> r.matchValue.trim()
                }
                onSave(r.copy(matchValue = value))
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriChips(value: Boolean?, yes: Int, no: Int, onChange: (Boolean?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(value == null, { onChange(null) }, label = { Text(stringResource(R.string.dna_no_change)) })
        FilterChip(value == true, { onChange(true) }, label = { Text(stringResource(yes)) })
        FilterChip(value == false, { onChange(false) }, label = { Text(stringResource(no)) })
    }
}
