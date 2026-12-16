package com.parallax.player.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.core.model.Orientation
import com.parallax.core.queue.Exclusion
import com.parallax.player.R
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.components.posterFrameMs
import com.parallax.player.ui.space.Toggle
import com.parallax.player.ui.theme.LocalPalette

private const val MIN = 60_000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuantumQueueScreen(onBack: () -> Unit, onOpenPlayer: () -> Unit, viewModel: QuantumQueueViewModel = hiltViewModel()) {
    val p = LocalPalette.current
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.qq_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::reset) { Text(stringResource(R.string.qq_reset)) }
        }
        val pv = preview
        if (pv == null) {
            LoadingState()
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(stringResource(R.string.qq_time))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null, 15 * MIN, 30 * MIN, 60 * MIN, 90 * MIN, 120 * MIN).forEach { ms ->
                            FilterChip(rules.stopAfterMs == ms, { viewModel.update { it.copy(stopAfterMs = ms) } },
                                label = { Text(if (ms == null) stringResource(R.string.qq_any) else Formatters.duration(ms)) })
                        }
                    }
                    Label(stringResource(R.string.qq_count))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null, 5, 10, 20, 50).forEach { n ->
                            FilterChip(rules.maxCount == n, { viewModel.update { it.copy(maxCount = n) } },
                                label = { Text(n?.toString() ?: stringResource(R.string.qq_any)) })
                        }
                    }
                    Label(stringResource(R.string.qq_length))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val options = listOf<Triple<Int, Long?, Long?>>(
                            Triple(R.string.qq_any, null, null),
                            Triple(R.string.qq_under_1, MIN, null),
                            Triple(R.string.qq_under_5, 5 * MIN, null),
                            Triple(R.string.qq_over_10, null, 10 * MIN),
                            Triple(R.string.qq_over_30, null, 30 * MIN),
                        )
                        options.forEach { (label, shorter, longer) ->
                            FilterChip(rules.shorterThanMs == shorter && rules.longerThanMs == longer,
                                { viewModel.update { it.copy(shorterThanMs = shorter, longerThanMs = longer) } }, label = { Text(stringResource(label)) })
                        }
                    }
                    Label(stringResource(R.string.qq_orientation))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to R.string.qq_any, Orientation.LANDSCAPE to R.string.qq_landscape, Orientation.PORTRAIT to R.string.qq_portrait).forEach { (o, label) ->
                            FilterChip(rules.orientation == o, { viewModel.update { it.copy(orientation = o) } }, label = { Text(stringResource(label)) })
                        }
                    }
                    if (pv.folders.size > 1) {
                        Label(stringResource(R.string.qq_folders))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pv.folders.forEach { f ->
                                val on = f in rules.folders
                                FilterChip(on, { viewModel.update { it.copy(folders = if (on) it.folders - f else it.folders + f) } }, label = { Text(f) })
                            }
                        }
                        Toggle(stringResource(R.string.qq_alternate), rules.alternateFolders, stringResource(R.string.qq_alternate_body), enabled = rules.folders.size >= 2) { v ->
                            viewModel.update { it.copy(alternateFolders = v) }
                        }
                    }
                    Toggle(stringResource(R.string.qq_skip_watched), rules.skipWatched) { v -> viewModel.update { it.copy(skipWatched = v) } }
                    Toggle(stringResource(R.string.qq_skip_recent), rules.skipWatchedWithinDays != null) { v ->
                        viewModel.update { it.copy(skipWatchedWithinDays = if (v) 7 else null) }
                    }
                    Toggle(stringResource(R.string.qq_unfinished_first), rules.unfinishedFirst) { v -> viewModel.update { it.copy(unfinishedFirst = v) } }
                    Toggle(stringResource(R.string.qq_shuffle), rules.shuffle) { v -> viewModel.update { it.copy(shuffle = v) } }
                }
            }
            item { HorizontalDivider(color = p.hairline) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        pluralStringResource(R.plurals.qq_summary, pv.plan.videos.size, pv.plan.videos.size, Formatters.duration(pv.plan.totalMs)),
                        style = MaterialTheme.typography.titleMedium, color = p.textPrimary,
                    )
                    if (pv.plan.unknownLengthCount > 0) {
                        Text(pluralStringResource(R.plurals.qq_unknown_length, pv.plan.unknownLengthCount, pv.plan.unknownLengthCount),
                            style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    val excluded = pv.plan.excluded.entries.filter { it.value > 0 }
                    val parts = excluded.map { (k, n) -> "$n ${exclusionLabel(k)}" }
                    if (excluded.isNotEmpty()) {
                        Text(
                            stringResource(R.string.qq_left_out, parts.joinToString(", ")),
                            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                        )
                    }
                    if (rules.pinnedIds.isNotEmpty() || rules.excludedIds.isNotEmpty()) {
                        TextButton(onClick = viewModel::clearOverrides) { Text(stringResource(R.string.qq_clear_overrides)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.play(pv.videos); onOpenPlayer() }, enabled = pv.videos.isNotEmpty()) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Text(stringResource(R.string.qq_play), Modifier.padding(start = 6.dp))
                        }
                        if (rules.shuffle) {
                            OutlinedButton(onClick = viewModel::reshuffle) {
                                Icon(Icons.Rounded.Shuffle, null)
                                Text(stringResource(R.string.qq_reshuffle), Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                    if (pv.videos.isEmpty()) {
                        Text(
                            stringResource(if (pv.librarySize == 0) R.string.qq_empty_library else R.string.qq_empty),
                            style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                        )
                    }
                }
            }
            itemsIndexed(pv.videos, key = { _, v -> v.id }) { i, v ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = p.textSecondary, modifier = Modifier.width(24.dp))
                    Box(Modifier.width(88.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
                        VideoThumbnail(v.uri, v.posterFrameMs(), Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Text(v.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 2)
                        Text(Formatters.duration(v.facts.durationMs, stringResource(R.string.value_unknown)), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    IconButton(onClick = { viewModel.pin(v.id) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.PushPin, stringResource(R.string.qq_pin), tint = if (v.id in rules.pinnedIds) p.accent else p.textPrimary)
                    }
                    IconButton(onClick = { viewModel.exclude(v.id) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.qq_exclude), tint = p.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = LocalPalette.current.textSecondary, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun exclusionLabel(e: Exclusion): String = stringResource(
    when (e) {
        Exclusion.EXCLUDED -> R.string.qq_x_excluded
        Exclusion.WATCHED -> R.string.qq_x_watched
        Exclusion.RECENTLY_WATCHED -> R.string.qq_x_recent
        Exclusion.TOO_LONG -> R.string.qq_x_too_long
        Exclusion.TOO_SHORT -> R.string.qq_x_too_short
        Exclusion.UNKNOWN_LENGTH -> R.string.qq_x_unknown
        Exclusion.ORIENTATION -> R.string.qq_x_orientation
        Exclusion.FOLDER -> R.string.qq_x_folder
        Exclusion.OTHER_DAY -> R.string.qq_x_other_day
        Exclusion.OVER_TIME -> R.string.qq_x_over_time
        Exclusion.OVER_COUNT -> R.string.qq_x_over_count
    },
)
