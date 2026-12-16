package com.parallax.player.ui.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.parallax.core.format.Formatters
import com.parallax.core.library.SmartMatch
import com.parallax.core.library.SmartPlaylist
import com.parallax.core.library.SmartPlaylists
import com.parallax.core.library.SmartRule
import com.parallax.core.library.SmartRuleKind
import com.parallax.core.library.SmartUnit
import com.parallax.core.query.SortField
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.settings.SmartPlaylistStore
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.library.labelRes
import com.parallax.player.ui.theme.LocalPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A loaded smart playlist: [playlist] is null when it no longer exists. */
data class SmartLoaded(val playlist: SmartPlaylist?, val videos: List<LibraryVideo>)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SmartPlaylistViewModel @Inject constructor(
    private val store: SmartPlaylistStore,
    library: LibraryRepository,
    private val controller: PlayerController,
) : ViewModel() {
    private val id = MutableStateFlow<String?>(null)

    /** Null while loading. */
    val loaded: StateFlow<SmartLoaded?> = id.filterNotNull().flatMapLatest { wanted ->
        combine(store.playlists.map { list -> list.firstOrNull { it.id == wanted } }, library.videos) { sp, videos ->
            if (sp == null) SmartLoaded(null, emptyList())
            else {
                val byId = videos.associateBy { it.id }
                SmartLoaded(sp, SmartPlaylists.evaluate(videos.map { it.facts }, sp, System.currentTimeMillis()).mapNotNull { byId[it.id] })
            }
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun open(playlistId: String) { id.value = playlistId }

    fun play(index: Int, onStarted: () -> Unit) = viewModelScope.launch {
        val videos = loaded.value?.videos ?: return@launch
        if (videos.isEmpty()) return@launch
        controller.play(videos.map { QueueEntry(it.uri, it.title, it.id) }, index.coerceIn(0, videos.lastIndex))
        onStarted()
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        id.value?.let { store.delete(it) }
        onDone()
    }
}

@HiltViewModel
class SmartEditorViewModel @Inject constructor(
    private val store: SmartPlaylistStore,
    library: LibraryRepository,
) : ViewModel() {
    private val _draft = MutableStateFlow<SmartPlaylist?>(null)
    val draft: StateFlow<SmartPlaylist?> = _draft

    /** How many videos the draft matches right now. */
    val matches: StateFlow<Int?> = combine(_draft, library.videos) { d, videos ->
        d?.let { SmartPlaylists.evaluate(videos.map { v -> v.facts }, it, System.currentTimeMillis()).size }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var opened = false

    /** Loads [id] for editing, or starts a new playlist when it is blank or gone. */
    fun open(id: String) {
        if (opened) return
        opened = true
        viewModelScope.launch {
            val existing = if (id.isBlank()) null else store.playlists.first().firstOrNull { it.id == id }
            _draft.value = existing ?: SmartPlaylist(
                id = "s${System.currentTimeMillis()}",
                name = "",
                rules = listOf(SmartRule(SmartRuleKind.UNWATCHED)),
            )
        }
    }

    fun update(change: (SmartPlaylist) -> SmartPlaylist) = _draft.update { it?.let(change) }

    fun updateRule(index: Int, change: (SmartRule) -> SmartRule) = update { p ->
        p.copy(rules = p.rules.mapIndexed { i, r -> if (i == index) change(r) else r })
    }

    fun save(onDone: (String) -> Unit) {
        val d = _draft.value ?: return
        if (!isValid(d)) return
        viewModelScope.launch {
            store.save(d.copy(name = d.name.trim()))
            onDone(d.id)
        }
    }

    companion object {
        fun isValid(p: SmartPlaylist) = p.name.isNotBlank() && p.rules.all { !it.kind.text || it.text.isNotBlank() }
    }
}

// ---- Labels ---------------------------------------------------------------

internal fun SmartRuleKind.labelRes(): Int = when (this) {
    SmartRuleKind.TITLE_CONTAINS -> R.string.smart_kind_title
    SmartRuleKind.FOLDER_IS -> R.string.smart_kind_folder
    SmartRuleKind.CODEC_IS -> R.string.smart_kind_codec
    SmartRuleKind.LONGER_THAN -> R.string.smart_kind_longer
    SmartRuleKind.SHORTER_THAN -> R.string.smart_kind_shorter
    SmartRuleKind.ADDED_WITHIN -> R.string.smart_kind_added
    SmartRuleKind.WATCHED_WITHIN -> R.string.smart_kind_watched_within
    SmartRuleKind.NOT_WATCHED_FOR -> R.string.smart_kind_not_watched_for
    SmartRuleKind.WATCHED_TIMES_AT_LEAST -> R.string.smart_kind_times
    SmartRuleKind.HEIGHT_AT_LEAST -> R.string.smart_kind_height
    SmartRuleKind.UNWATCHED -> R.string.smart_kind_unwatched
    SmartRuleKind.IN_PROGRESS -> R.string.smart_kind_in_progress
    SmartRuleKind.FINISHED -> R.string.smart_kind_finished
    SmartRuleKind.FAVORITE -> R.string.smart_kind_favorite
    SmartRuleKind.HDR -> R.string.smart_kind_hdr
    SmartRuleKind.HAS_SUBTITLES -> R.string.smart_kind_subtitles
}

private fun SmartUnit.labelRes(): Int = when (this) {
    SmartUnit.MINUTES -> R.string.smart_unit_minutes
    SmartUnit.DAYS -> R.string.smart_unit_days
    SmartUnit.TIMES -> R.string.smart_unit_times
    SmartUnit.PIXELS -> R.string.smart_unit_pixels
}

internal fun suggestionNameRes(id: String): Int? = when (id) {
    "continue" -> R.string.smart_suggest_continue
    "unwatched" -> R.string.smart_suggest_unwatched
    "favorites" -> R.string.smart_suggest_favorites
    "short" -> R.string.smart_suggest_short
    "long" -> R.string.smart_suggest_long
    "week" -> R.string.smart_suggest_week
    "forgotten" -> R.string.smart_suggest_forgotten
    "hdr" -> R.string.smart_suggest_hdr
    else -> null
}

/** One line describing a rule, such as "Longer than: 60 minutes" or "Not: Favourite". */
@Composable
internal fun ruleText(r: SmartRule): String {
    val kind = stringResource(r.kind.labelRes())
    val base = when {
        r.kind.text -> stringResource(R.string.smart_rule_value, kind, r.text)
        r.kind.unit != null -> stringResource(R.string.smart_rule_value, kind, "${r.number} ${stringResource(r.kind.unit!!.labelRes())}")
        else -> kind
    }
    return if (r.negate) stringResource(R.string.smart_rule_not, base) else base
}

@Composable
internal fun rulesSummary(p: SmartPlaylist): String {
    if (p.rules.isEmpty()) return stringResource(R.string.smart_every_video)
    val parts = p.rules.map { ruleText(it) }
    return parts.joinToString(stringResource(if (p.match == SmartMatch.ALL) R.string.smart_join_all else R.string.smart_join_any))
}

// ---- Screens --------------------------------------------------------------

@Composable
fun SmartPlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: SmartPlaylistViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(playlistId) { viewModel.open(playlistId) }
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    val sp = loaded?.playlist
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(sp?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { onEdit(playlistId) }, enabled = sp != null) { Icon(Icons.Rounded.Edit, stringResource(R.string.smart_edit), tint = p.textPrimary) }
            IconButton(onClick = { deleting = true }, enabled = sp != null) { Icon(Icons.Rounded.Delete, stringResource(R.string.playlist_delete), tint = p.textPrimary) }
        }
        val l = loaded
        when {
            l == null -> LoadingState()
            l.playlist == null -> MessageState(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.smart_gone_title),
                body = stringResource(R.string.smart_gone_body),
                primaryLabel = stringResource(R.string.action_back),
                onPrimary = onBack,
            )
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(rulesSummary(l.playlist), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
                    val total = l.videos.sumOf { it.facts.durationMs ?: 0L }
                    Text(
                        stringResource(R.string.smart_summary, pluralStringResource(R.plurals.smart_videos, l.videos.size, l.videos.size), Formatters.duration(total)),
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 4.dp),
                    )
                    Button(onClick = { viewModel.play(0, onOpenPlayer) }, enabled = l.videos.isNotEmpty(), modifier = Modifier.padding(top = 8.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Text(stringResource(R.string.playlist_play), modifier = Modifier.padding(start = 6.dp))
                    }
                    Text(stringResource(R.string.smart_live_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 6.dp))
                }
                if (l.videos.isEmpty()) {
                    item {
                        Text(stringResource(R.string.smart_no_match), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.padding(top = 16.dp))
                    }
                }
                itemsIndexed(l.videos, key = { _, v -> v.id }) { index, v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                            .clickable { viewModel.play(index, onOpenPlayer) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VideoThumbnail(v.uri, null, Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(8.dp)))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(v.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Formatters.duration(v.facts.durationMs), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                        }
                    }
                }
            }
        }
    }
    if (deleting && sp != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.playlist_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_body)) },
            confirmButton = { TextButton(onClick = { deleting = false; viewModel.delete(onBack) }) { Text(stringResource(R.string.playlist_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private val SORT_FIELDS = listOf(
    SortField.DATE_ADDED, SortField.TITLE, SortField.DURATION, SortField.LAST_WATCHED,
    SortField.WATCH_COUNT, SortField.SIZE, SortField.DATE_TAKEN, SortField.FOLDER,
)

@Composable
fun SmartPlaylistEditorScreen(
    playlistId: String,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: SmartEditorViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    LaunchedEffect(playlistId) { viewModel.open(playlistId) }
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val matches by viewModel.matches.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(
                stringResource(if (playlistId.isBlank()) R.string.smart_new else R.string.smart_edit),
                style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f),
            )
            val d = draft
            TextButton(onClick = { viewModel.save(onSaved) }, enabled = d != null && SmartEditorViewModel.isValid(d)) {
                Text(stringResource(R.string.action_save))
            }
        }
        val d = draft ?: run { LoadingState(); return@Column }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                d.name, { v -> viewModel.update { it.copy(name = v.take(60)) } },
                label = { Text(stringResource(R.string.playlist_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                matches?.let { pluralStringResource(R.plurals.smart_matches_now, it, it) } ?: stringResource(R.string.smart_counting),
                style = MaterialTheme.typography.bodyMedium, color = p.accent,
            )

            Text(stringResource(R.string.smart_match_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(d.match == SmartMatch.ALL, { viewModel.update { it.copy(match = SmartMatch.ALL) } }, label = { Text(stringResource(R.string.smart_match_all)) })
                FilterChip(d.match == SmartMatch.ANY, { viewModel.update { it.copy(match = SmartMatch.ANY) } }, label = { Text(stringResource(R.string.smart_match_any)) })
            }

            d.rules.forEachIndexed { index, rule -> RuleEditor(rule, index, viewModel) }
            if (d.rules.isEmpty()) {
                Text(stringResource(R.string.smart_every_video), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            }
            AddRuleButton { kind ->
                viewModel.update {
                    it.copy(rules = it.rules + SmartRule(kind, number = when (kind.unit) {
                        SmartUnit.MINUTES -> 10; SmartUnit.DAYS -> 30; SmartUnit.TIMES -> 2; SmartUnit.PIXELS -> 1080; null -> 0
                    }))
                }
            }

            Text(stringResource(R.string.smart_sort_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SORT_FIELDS.forEach { f ->
                    FilterChip(d.sort.field == f, { viewModel.update { it.copy(sort = it.sort.copy(field = f)) } }, label = { Text(stringResource(f.labelRes())) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(d.sort.descending, { viewModel.update { it.copy(sort = it.sort.copy(descending = true)) } }, label = { Text(stringResource(R.string.sort_desc)) })
                FilterChip(!d.sort.descending, { viewModel.update { it.copy(sort = it.sort.copy(descending = false)) } }, label = { Text(stringResource(R.string.sort_asc)) })
            }

            Text(stringResource(R.string.smart_limit_title), style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf<Int?>(null, 10, 25, 50, 100).forEach { n ->
                    FilterChip(
                        d.limit == n, { viewModel.update { it.copy(limit = n) } },
                        label = { Text(if (n == null) stringResource(R.string.smart_limit_none) else stringResource(R.string.smart_limit_n, n)) },
                    )
                }
            }
            Text(stringResource(R.string.smart_live_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun RuleEditor(rule: SmartRule, index: Int, vm: SmartEditorViewModel) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(rule.kind.labelRes()), style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.update { pl -> pl.copy(rules = pl.rules.filterIndexed { i, _ -> i != index }) } }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.smart_remove_rule), tint = p.textSecondary)
            }
        }
        if (rule.kind.text) {
            OutlinedTextField(
                rule.text, { v -> vm.updateRule(index) { it.copy(text = v.take(80)) } },
                singleLine = true, label = { Text(stringResource(R.string.smart_value)) }, modifier = Modifier.fillMaxWidth(),
                isError = rule.text.isBlank(),
            )
        }
        rule.kind.unit?.let { unit ->
            var text by remember(index, rule.kind) { mutableStateOf(rule.number.toString()) }
            OutlinedTextField(
                text,
                { v ->
                    text = v.filter { it.isDigit() }.take(6)
                    text.toLongOrNull()?.let { n -> vm.updateRule(index) { it.copy(number = n) } }
                },
                singleLine = true,
                label = { Text(stringResource(unit.labelRes())) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FilterChip(rule.negate, { vm.updateRule(index) { it.copy(negate = !it.negate) } }, label = { Text(stringResource(R.string.smart_negate)) })
    }
}

@Composable
private fun AddRuleButton(onAdd: (SmartRuleKind) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Text(stringResource(R.string.smart_add_rule), modifier = Modifier.padding(start = 6.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SmartRuleKind.entries.forEach { kind ->
                DropdownMenuItem(text = { Text(stringResource(kind.labelRes())) }, onClick = { open = false; onAdd(kind) })
            }
        }
    }
}
