package com.parallax.player.ui.library

import androidx.compose.material.icons.rounded.AutoAwesomeMotion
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
    var sortOpen by remember { mutableStateOf(false) }
    var layoutOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val ready = state as? LibraryUiState.Ready
        ScreenHeader(
            title = stringResource(R.string.nav_library),
            subtitle = ready?.let { pluralStringResource(R.plurals.library_count_of, it.videos.size, it.videos.size, it.total) },
            actions = {
                IconButton(onClick = onOpenPlaylists) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.playlists_title))
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.Rounded.AutoAwesomeMotion, stringResource(R.string.qq_title))
                }
                if (ready != null) {
                    Box {
                        IconButton(onClick = { sortOpen = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.cd_sort))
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
                    }
                    Box {
                        IconButton(onClick = { layoutOpen = true }) {
                            Icon(Icons.Rounded.GridView, stringResource(R.string.cd_layout))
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
            },
        )
        when (val s = state) {
            LibraryUiState.Loading -> LoadingState()
            LibraryUiState.NoAccess -> NoAccessState()
            is LibraryUiState.Ready -> LibraryContent(s, viewModel, onOpenDetails, onPlay)
        }
    }
}

@Composable
private fun LibraryContent(
    s: LibraryUiState.Ready,
    vm: LibraryViewModel,
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        if (s.partial) PartialAccessBanner()
        OutlinedTextField(
            value = s.query.filter.text,
            onValueChange = vm::setText,
            placeholder = { Text(stringResource(R.string.library_search_hint)) },
            singleLine = true,
            trailingIcon = {
                if (s.query.filter.text.isNotEmpty()) {
                    IconButton(onClick = { vm.setText("") }) { Icon(Icons.Rounded.Clear, stringResource(R.string.cd_clear)) }
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.query.filter.activeCount > 0) {
                item {
                    FilterChip(
                        selected = false,
                        onClick = vm::clearFilters,
                        label = { Text(stringResource(R.string.library_clear_filters)) },
                        leadingIcon = { Icon(Icons.Rounded.FilterAltOff, null) },
                    )
                }
            }
            items(QuickFilter.entries.toList()) { f ->
                FilterChip(
                    selected = f in s.active,
                    onClick = { vm.toggle(f) },
                    label = { Text(stringResource(f.labelRes())) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = p.accent.copy(alpha = 0.2f)),
                )
            }
            s.query.filter.folders.firstOrNull()?.let { folder ->
                item {
                    FilterChip(
                        selected = true,
                        onClick = { vm.setFolder(null) },
                        label = { Text(folder.ifEmpty { stringResource(R.string.library_no_folder) }) },
                        trailingIcon = { Icon(Icons.Rounded.Clear, stringResource(R.string.cd_clear)) },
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
            LibraryLayout.GRID -> VideoGrid(s.videos, minWidth = 168, aspect = 16f / 9f, showMeta = true, play, onOpenDetails)
            LibraryLayout.POSTERS -> VideoGrid(s.videos, minWidth = 120, aspect = 2f / 3f, showMeta = false, play, onOpenDetails)
            LibraryLayout.LIST, LibraryLayout.COMPACT -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(s.videos.size, key = { s.videos[it].id }) { i ->
                    val v = s.videos[i]
                    VideoRow(v, onClick = { play(i) }, onLongClick = { onOpenDetails(v.id) }, compact = s.layout == LibraryLayout.COMPACT)
                }
            }
            LibraryLayout.FOLDERS -> if (s.query.filter.folders.isEmpty()) {
                FolderGrid(s.folders, onOpen = vm::setFolder)
            } else {
                VideoGrid(s.videos, minWidth = 168, aspect = 16f / 9f, showMeta = true, play, onOpenDetails)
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
    onPlay: (Int) -> Unit,
    onOpenDetails: (Long) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minWidth.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(videos.size, key = { videos[it].id }) { i ->
            val v = videos[i]
            VideoCard(v, onClick = { onPlay(i) }, onLongClick = { onOpenDetails(v.id) }, aspect = aspect, showMeta = showMeta)
        }
    }
}

@Composable
private fun FolderGrid(folders: List<FolderSummary>, onOpen: (String) -> Unit) {
    val p = LocalPalette.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(168.dp),
        contentPadding = PaddingValues(16.dp),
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
