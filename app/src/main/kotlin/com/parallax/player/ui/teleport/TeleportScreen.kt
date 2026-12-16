package com.parallax.player.ui.teleport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.analysis.TeleportReason
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun TeleportScreen(onBack: () -> Unit, onOpenPlayer: () -> Unit, viewModel: TeleportViewModel = hiltViewModel()) {
    val p = LocalPalette.current
    val result by viewModel.result.collectAsStateWithLifecycle()
    val coverage by viewModel.coverage.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.teleport_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.teleport_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search(text) }),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.teleport_example_silent, R.string.teleport_example_loud, R.string.teleport_example_blue).forEach { res ->
                    val example = stringResource(res)
                    AssistChip(onClick = { text = example; viewModel.search(example) }, label = { Text(example) })
                }
            }
            Text(
                stringResource(R.string.teleport_coverage, coverage.analyzed, coverage.total, coverage.withSubtitles),
                style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
            )
        }
        when (val r = result) {
            TeleportResult.Idle -> MessageState(
                icon = Icons.Rounded.TravelExplore,
                title = stringResource(R.string.teleport_idle_title),
                body = stringResource(R.string.teleport_idle_body),
            )
            TeleportResult.Searching -> LoadingState(label = stringResource(R.string.teleport_searching))
            is TeleportResult.Unsupported -> MessageState(
                icon = Icons.Rounded.TravelExplore,
                title = stringResource(R.string.teleport_unsupported_title),
                body = stringResource(R.string.teleport_unsupported_body, r.text),
            )
            is TeleportResult.Done -> if (r.hits.isEmpty()) {
                MessageState(
                    icon = Icons.Rounded.TravelExplore,
                    title = stringResource(R.string.teleport_empty_title),
                    body = stringResource(R.string.teleport_empty_body),
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(pluralStringResource(R.plurals.teleport_hits, r.hits.size, r.hits.size), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                    }
                    items(r.hits, key = { (h, v) -> "${v.id}:${h.startMs}:${h.reason}" }) { (h, v) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                                .clickable { viewModel.play(h, v); onOpenPlayer() }.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))) {
                                VideoThumbnail(v.uri, h.startMs, Modifier.fillMaxSize())
                            }
                            Column(Modifier.weight(1f)) {
                                Text(v.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 1)
                                Text(
                                    "${Formatters.duration(h.startMs)}–${Formatters.duration(h.endMs)} · ${reasonLabel(h.reason)}",
                                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                                )
                                h.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.accent, maxLines = 2) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun reasonLabel(r: TeleportReason): String = stringResource(
    when (r) {
        TeleportReason.SILENCE -> R.string.teleport_reason_silence
        TeleportReason.LOUD -> R.string.teleport_reason_loud
        TeleportReason.MOTION -> R.string.teleport_reason_motion
        TeleportReason.SCENE_CHANGE -> R.string.teleport_reason_scene
        TeleportReason.COLOR -> R.string.teleport_reason_color
        TeleportReason.WORDS -> R.string.teleport_reason_words
    },
)
