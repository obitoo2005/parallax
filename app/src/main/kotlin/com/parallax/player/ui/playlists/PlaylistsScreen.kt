package com.parallax.player.ui.playlists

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.PlaylistItem
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun PlaylistsScreen(
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onOpenSmart: (String) -> Unit = {},
    onNewSmart: () -> Unit = {},
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val smart by viewModel.smart.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.playlists_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = { creating = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.playlist_new), tint = p.textPrimary) }
        }
        val list = playlists
        val smartList = smart
        when {
            list == null || smartList == null -> LoadingState()
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SmartSection(smartList, onOpenSmart, onNewSmart) { sp, name -> viewModel.addSuggestion(sp, name, onOpenSmart) }
                }
                item {
                    Text(
                        stringResource(R.string.playlists_manual_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                if (list.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).padding(16.dp)) {
                            Text(stringResource(R.string.playlists_empty_title), style = MaterialTheme.typography.bodyLarge, color = p.textPrimary)
                            Text(stringResource(R.string.playlists_empty_body), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                            TextButton(onClick = { creating = true }) { Text(stringResource(R.string.playlist_new)) }
                        }
                    }
                }
                items(list, key = { it.playlist.id }) { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                            .clickable { onOpen(s.playlist.id) }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = p.accent)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(s.playlist.name, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pluralStringResource(R.plurals.playlist_count, s.count, s.count), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        NameDialog(stringResource(R.string.playlist_new), "", onDismiss = { creating = false }) { name ->
            viewModel.create(name) { onOpen(it) }
            creating = false
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SmartSection(
    list: List<SmartSummary>,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onAddSuggestion: (com.parallax.core.library.SmartPlaylist, String) -> Unit,
) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.smart_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = onNew) { Text(stringResource(R.string.smart_new)) }
        }
        Text(stringResource(R.string.smart_intro), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        list.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                    .clickable { onOpen(s.playlist.id) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(s.playlist.name, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        pluralStringResource(R.plurals.smart_videos, s.count, s.count) + " · " + rulesSummary(s.playlist),
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        val saved = list.map { it.playlist.id }.toSet()
        val offers = com.parallax.core.library.SmartPlaylists.suggestions.filter { it.id !in saved }
        if (offers.isNotEmpty()) {
            Text(stringResource(R.string.smart_suggestions), style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                offers.forEach { sp ->
                    val name = suggestionNameRes(sp.id)?.let { stringResource(it) } ?: sp.name
                    androidx.compose.material3.AssistChip(
                        onClick = { onAddSuggestion(sp, name) },
                        label = { Text(name) },
                        leadingIcon = { Icon(Icons.Rounded.Add, null) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.playlist_name)) })
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    listViewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(playlistId) { viewModel.open(playlistId) }
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val export by viewModel.export.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(playlist?.name ?: "", style = MaterialTheme.typography.titleLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { renaming = true }, enabled = playlist != null) { Icon(Icons.Rounded.Edit, stringResource(R.string.cd_rename), tint = p.textPrimary) }
            IconButton(onClick = { deleting = true }, enabled = playlist != null) { Icon(Icons.Rounded.Delete, stringResource(R.string.playlist_delete), tint = p.textPrimary) }
        }
        val list = items
        when {
            list == null -> LoadingState()
            list.isEmpty() -> MessageState(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                title = stringResource(R.string.playlist_empty_title),
                body = stringResource(R.string.playlist_empty_body),
            )
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val total = list.mapNotNull { it.lengthMs }.sum()
                    val missing = list.count { it.video == null }
                    Text(
                        stringResource(R.string.playlist_summary, list.size, Formatters.duration(total)),
                        style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                    )
                    if (missing > 0) {
                        Text(pluralStringResource(R.plurals.playlist_missing, missing, missing), style = MaterialTheme.typography.bodySmall, color = p.danger)
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.play(0, onOpenPlayer) }, enabled = missing < list.size) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Text(stringResource(R.string.playlist_play), modifier = Modifier.padding(start = 6.dp))
                        }
                        OutlinedButton(onClick = viewModel::exportVideo, enabled = export.progress == null && missing < list.size) {
                            Text(stringResource(R.string.playlist_export))
                        }
                    }
                    export.progress?.let { pr ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            LinearProgressIndicator(progress = { pr / 100f }, modifier = Modifier.weight(1f))
                            IconButton(onClick = viewModel::cancelExport) { Icon(Icons.Rounded.Close, stringResource(R.string.action_cancel), tint = p.textPrimary) }
                        }
                        Text(stringResource(R.string.playlist_exporting, pr), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    export.message?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = p.accent, modifier = Modifier.padding(top = 6.dp).clickable(onClick = viewModel::clearExportMessage))
                    }
                    Text(stringResource(R.string.playlist_export_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 6.dp))
                }
                items(list.withIndex().toList(), key = { it.value.entry.id }) { (index, item) ->
                    EntryRow(item, index, list.size, onPlay = { viewModel.play(index, onOpenPlayer) }, onMove = { viewModel.move(item, it) }, onRemove = { viewModel.remove(item) })
                }
            }
        }
    }
    val pl = playlist
    if (renaming && pl != null) {
        NameDialog(stringResource(R.string.cd_rename), pl.name, onDismiss = { renaming = false }) { listViewModel.rename(pl, it); renaming = false }
    }
    if (deleting && pl != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.playlist_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_body)) },
            confirmButton = { TextButton(onClick = { listViewModel.delete(pl); deleting = false; onBack() }) { Text(stringResource(R.string.playlist_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun EntryRow(item: PlaylistItem, index: Int, count: Int, onPlay: () -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    val p = LocalPalette.current
    val v = item.video
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
            .clickable(enabled = v != null, onClick = onPlay).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(p.hairline), contentAlignment = Alignment.Center) {
            if (v != null) VideoThumbnail(v.uri, item.entry.clipStartMs ?: (v.facts.durationMs?.div(3)), Modifier.fillMaxSize())
            else Icon(Icons.Rounded.VideoFile, null, tint = p.textSecondary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(v?.title ?: item.entry.displayName, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    v == null -> stringResource(R.string.playlist_entry_missing)
                    item.isClip -> stringResource(
                        R.string.playlist_range,
                        Formatters.duration(item.startMs),
                        Formatters.duration(item.endMs),
                        Formatters.duration(item.lengthMs),
                    )
                    else -> stringResource(R.string.playlist_whole, Formatters.duration(item.lengthMs))
                },
                style = MaterialTheme.typography.bodySmall, color = if (v == null) p.danger else p.textSecondary,
            )
        }
        Column {
            IconButton(onClick = { onMove(-1) }, enabled = index > 0) { Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.cd_move_up), tint = p.textPrimary) }
            IconButton(onClick = { onMove(1) }, enabled = index < count - 1) { Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.cd_move_down), tint = p.textPrimary) }
        }
        IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, stringResource(R.string.playlist_remove), tint = p.textPrimary) }
    }
}

/**
 * Picks a playlist (or names a new one) for [videoId]. With [ranges] only those parts are added,
 * each as a temporal playlist segment; without, the whole video.
 */
@Composable
fun AddToPlaylistDialog(
    videoId: Long,
    ranges: List<Pair<Long, Long>>?,
    onDone: (added: Boolean) -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var newName by remember { mutableStateOf("") }
    val parts = ranges?.filter { it.second > it.first }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text(stringResource(R.string.playlist_add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when {
                        parts == null -> stringResource(R.string.playlist_add_whole)
                        parts.size == 1 -> stringResource(R.string.playlist_add_range, Formatters.duration(parts[0].first), Formatters.duration(parts[0].second))
                        else -> pluralStringResource(R.plurals.playlist_add_scenes, parts.size, parts.size)
                    },
                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                )
                playlists.orEmpty().take(8).forEach { s ->
                    Text(
                        s.playlist.name, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.add(videoId, s.playlist.id, null, parts, onDone) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                    )
                }
                OutlinedTextField(newName, { newName = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.playlist_new_name)) })
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.add(videoId, null, newName.trim(), parts, onDone) }, enabled = newName.isNotBlank()) {
                Text(stringResource(R.string.playlist_create_add))
            }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

