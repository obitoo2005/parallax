package com.parallax.player.ui.library

import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import com.parallax.core.format.Formatters
import com.parallax.player.ui.components.LocalBottomInset
import com.parallax.player.ui.components.LocalVideoActions
import com.parallax.player.ui.components.PillChip
import com.parallax.player.ui.theme.IconSizes
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.query.SortField
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.settings.LibraryLayout
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.NoAccessState
import com.parallax.player.ui.components.PartialAccessBanner
import com.parallax.player.ui.components.ScreenHeader
import com.parallax.player.ui.components.VideoCard
import com.parallax.player.ui.components.VideoRow
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.components.posterFrameMs
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun LibraryScreen(
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenPlaylists: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    var menuOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var layoutOpen by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val ready = state as? LibraryUiState.Ready
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.nav_library), style = MaterialTheme.typography.displaySmall, color = p.textPrimary)
                if (ready != null) {
                    val bytes = remember(ready.videos) { ready.videos.sumOf { it.facts.sizeBytes ?: 0L } }
                    Text(
                        pluralStringResource(R.plurals.library_header_count, ready.videos.size, ready.videos.size, Formatters.bytes(bytes)),
                        style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                    )
                }
            }
            IconButton(onClick = { searching = !searching; if (!searching) viewModel.setText("") }) {
                Icon(Icons.Rounded.Search, stringResource(R.string.library_search_hint), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
            }
            if (ready != null) {
                val grid = ready.layout == LibraryLayout.GRID || ready.layout == LibraryLayout.POSTERS
                IconButton(onClick = { viewModel.setLayout(if (grid) LibraryLayout.LIST else LibraryLayout.GRID) }) {
                    Icon(
                        if (grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        stringResource(R.string.cd_layout), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium),
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.library_options), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
                    }
                    DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_sort)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) },
                            onClick = { menuOpen = false; sortOpen = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_layout)) },
                            leadingIcon = { Icon(Icons.Rounded.GridView, null) },
                            onClick = { menuOpen = false; layoutOpen = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_title)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                            onClick = { menuOpen = false; onOpenPlaylists() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.qq_title)) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesomeMotion, null) },
                            onClick = { menuOpen = false; onOpenQueue() },
                        )
                    }
                    DropdownMenu(sortOpen, onDismissRequest = { sortOpen = false }) {
                        SortField.entries.forEach { field ->
                            val current = ready.query.sort
                            DropdownMenuItem(
                                text = { Text(stringResource(field.labelRes())) },
                                trailingIcon = {
                                    if (current.field == field) {
                                        Text(stringResource(if (current.descending) R.string.sort_desc else R.string.sort_asc))
                                    }
                                },
                                onClick = { viewModel.setSort(field); sortOpen = false },
                            )
                        }
                    }
                    DropdownMenu(layoutOpen, onDismissRequest = { layoutOpen = false }) {
                        LibraryLayout.entries.forEach { layout ->
                            DropdownMenuItem(
                                text = { Text(stringResource(layout.labelRes())) },
                                trailingIcon = { if (ready.layout == layout) Icon(Icons.Rounded.Check, null) },
                                onClick = { viewModel.setLayout(layout); layoutOpen = false },
                            )
                        }
                    }
                }
            }
        }
        when (val s = state) {
            LibraryUiState.Loading -> LoadingState()
            LibraryUiState.NoAccess -> NoAccessState()
            is LibraryUiState.Ready -> LibraryContent(s, viewModel, searching || s.query.filter.text.isNotEmpty(), onOpenDetails, onPlay)
        }
    }
}

@Composable
private fun LibraryContent(
    s: LibraryUiState.Ready,
    vm: LibraryViewModel,
    showSearch: Boolean,
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
) {
    val p = LocalPalette.current
    val actions = LocalVideoActions.current
    val bottom = LocalBottomInset.current + 16.dp
    Column(Modifier.fillMaxSize()) {
        if (s.partial) PartialAccessBanner()
        if (showSearch) {
            OutlinedTextField(
                value = s.query.filter.text,
                onValueChange = vm::setText,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (s.query.filter.text.isNotEmpty()) {
                        IconButton(onClick = { vm.setText("") }) { Icon(Icons.Rounded.Clear, stringResource(R.string.cd_clear)) }
                    }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                PillChip(stringResource(R.string.library_filter_all), selected = s.query.filter.activeCount == 0, onClick = vm::clearFilters)
            }
            items(QuickFilter.entries.toList()) { f ->
                PillChip(stringResource(f.labelRes()), selected = f in s.active, onClick = { vm.toggle(f) })
            }
            s.query.filter.folders.firstOrNull()?.let { folder ->
                item {
                    PillChip(
                        folder.ifEmpty { stringResource(R.string.library_no_folder) },
                        selected = true, onClick = { vm.setFolder(null) }, leading = Icons.Rounded.Clear,
                    )
                }
            }
        }
        if (s.description != null) {
            Text(
                stringResource(R.string.library_showing, s.description),
                style = MaterialTheme.typography.bodySmall,
                color = p.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (s.videos.isEmpty()) {
            if (s.scanning) {
                LoadingState(label = stringResource(R.string.library_scanning))
            } else if (s.total == 0) {
                MessageState(
                    icon = Icons.Rounded.GridView,
                    title = stringResource(R.string.library_empty_title),
                    body = stringResource(R.string.library_empty_body),
                )
            } else {
                MessageState(
                    icon = Icons.Rounded.FilterAltOff,
                    title = stringResource(R.string.library_no_match_title),
                    body = stringResource(R.string.library_no_match_body),
                    primaryLabel = stringResource(R.string.library_clear_filters),
                    onPrimary = vm::clearFilters,
                )
            }
            return@Column
        }
        val play: (Int) -> Unit = { i -> onPlay(s.videos, i) }
        when (s.layout) {
            LibraryLayout.GRID -> VideoGrid(s.videos, minWidth = 168, aspect = 16f / 9f, showMeta = true, bottom, play, actions)
            LibraryLayout.POSTERS -> VideoGrid(s.videos, minWidth = 120, aspect = 2f / 3f, showMeta = false, bottom, play, actions)
            LibraryLayout.LIST, LibraryLayout.COMPACT -> LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = bottom)) {
                items(s.videos.size, key = { s.videos[it].id }) { i ->
                    val v = s.videos[i]
                    VideoRow(
                        v, onClick = { play(i) }, onLongClick = { actions(v) },
                        compact = s.layout == LibraryLayout.COMPACT, onMore = { actions(v) },
                    )
                }
            }
            LibraryLayout.FOLDERS -> if (s.query.filter.folders.isEmpty()) {
                FolderGrid(s.folders, bottom, onOpen = vm::setFolder)
            } else {
                VideoGrid(s.videos, minWidth = 168, aspect = 16f / 9f, showMeta = true, bottom, play, actions)
            }
        }
    }
}

@Composable
private fun VideoGrid(
    videos: List<LibraryVideo>,
    minWidth: Int,
    aspect: Float,
    showMeta: Boolean,
    bottom: Dp,
    onPlay: (Int) -> Unit,
    onMore: (LibraryVideo) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minWidth.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(videos.size, key = { videos[it].id }) { i ->
            val v = videos[i]
            VideoCard(v, onClick = { onPlay(i) }, onLongClick = { onMore(v) }, aspect = aspect, showMeta = showMeta)
        }
    }
}

@Composable
private fun FolderGrid(folders: List<FolderSummary>, bottom: Dp, onOpen: (String) -> Unit) {
    val p = LocalPalette.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(168.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(folders, key = { it.name }) { folder ->
            Column(Modifier.clickable { onOpen(folder.name) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
                    VideoThumbnail(folder.cover.uri, folder.cover.posterFrameMs(), Modifier.fillMaxSize())
                }
                Text(
                    folder.name.ifEmpty { stringResource(R.string.library_no_folder) },
                    style = MaterialTheme.typography.titleSmall, color = p.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                )
                Text(pluralStringResource(R.plurals.video_count, folder.count, folder.count), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            }
        }
    }
}

fun SortField.labelRes(): Int = when (this) {
    SortField.DATE_ADDED -> R.string.sort_date_added
    SortField.DATE_TAKEN -> R.string.sort_date_taken
    SortField.DATE_MODIFIED -> R.string.sort_date_modified
    SortField.TITLE -> R.string.sort_title
    SortField.DURATION -> R.string.sort_duration
    SortField.SIZE -> R.string.sort_size
    SortField.RESOLUTION -> R.string.sort_resolution
    SortField.FRAME_RATE -> R.string.sort_frame_rate
    SortField.BITRATE -> R.string.sort_bitrate
    SortField.LAST_WATCHED -> R.string.sort_last_watched
    SortField.WATCH_COUNT -> R.string.sort_watch_count
    SortField.FOLDER -> R.string.sort_folder
}

private fun LibraryLayout.labelRes(): Int = when (this) {
    LibraryLayout.GRID -> R.string.layout_grid
    LibraryLayout.LIST -> R.string.layout_list
    LibraryLayout.COMPACT -> R.string.layout_compact
    LibraryLayout.POSTERS -> R.string.layout_posters
    LibraryLayout.FOLDERS -> R.string.layout_folders
}

private fun QuickFilter.labelRes(): Int = when (this) {
    QuickFilter.UNWATCHED -> R.string.filter_unwatched
    QuickFilter.IN_PROGRESS -> R.string.filter_in_progress
    QuickFilter.FAVORITES -> R.string.filter_favorites
    QuickFilter.LANDSCAPE -> R.string.filter_landscape
    QuickFilter.PORTRAIT -> R.string.filter_portrait
    QuickFilter.UHD -> R.string.filter_4k
    QuickFilter.HDR -> R.string.filter_hdr
    QuickFilter.SHORT -> R.string.filter_short
    QuickFilter.LONG -> R.string.filter_long
    QuickFilter.PROBLEMS -> R.string.filter_problems
}
