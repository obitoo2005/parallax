package com.parallax.player.ui.library

import com.parallax.player.ui.theme.AppIcons
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import com.parallax.core.format.Formatters
import com.parallax.player.ui.components.LocalBottomInset
import com.parallax.player.ui.components.LocalVideoActions
import com.parallax.player.ui.components.PillChip
import com.parallax.player.ui.theme.IconSizes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.parallax.player.ui.components.glass.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.parallax.player.ui.components.glass.OutlinedTextField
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
import com.parallax.player.ui.theme.liquidPress
import com.parallax.player.ui.theme.glassSurface
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height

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
    // Picking several videos: a long press starts it, taps then tick and untick.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val readyNow = state as? LibraryUiState.Ready
    // Videos that left the library (deleted, filtered out) drop out of the selection.
    val selectedVideos = remember(readyNow?.videos, selectedIds) {
        readyNow?.videos.orEmpty().filter { it.id in selectedIds }
    }
    val endSelection = { selecting = false; selectedIds = emptySet() }
    if (selecting) androidx.activity.compose.BackHandler(onBack = endSelection)
    else if (readyNow?.openFolder != null) androidx.activity.compose.BackHandler { viewModel.openFolder(null) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val ready = state as? LibraryUiState.Ready
        if (selecting && ready != null) {
            SelectionHeader(
                count = selectedVideos.size,
                allSelected = selectedVideos.size == ready.videos.size && ready.videos.isNotEmpty(),
                onSelectAll = { all -> selectedIds = if (all) ready.videos.map { it.id }.toSet() else emptySet() },
                onDone = endSelection,
            )
        } else Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.nav_library), style = MaterialTheme.typography.displaySmall, color = p.textPrimary)
                if (ready != null) {
                    val bytes = remember(ready.matched) { ready.matched.sumOf { it.facts.sizeBytes ?: 0L } }
                    Text(
                        pluralStringResource(R.plurals.library_header_count, ready.matched.size, ready.matched.size, Formatters.bytes(bytes)),
                        style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                    )
                }
            }
            IconButton(onClick = { searching = !searching; if (!searching) viewModel.setText("") }) {
                Icon(AppIcons.Search, stringResource(R.string.library_search_hint), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
            }
            if (ready != null) {
                val grid = ready.layout == LibraryLayout.GRID || ready.layout == LibraryLayout.POSTERS
                IconButton(onClick = { viewModel.setLayout(if (grid) LibraryLayout.LIST else LibraryLayout.GRID) }) {
                    Icon(
                        if (grid) AppIcons.ViewList else AppIcons.GridView,
                        stringResource(R.string.cd_layout), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium),
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(AppIcons.MoreVert, stringResource(R.string.library_options), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
                    }
                    DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!ready.byFolders || ready.openFolder != null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_select)) },
                            leadingIcon = { Icon(AppIcons.CheckCircleOutline, null) },
                            onClick = { menuOpen = false; selecting = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_sort)) },
                            leadingIcon = { Icon(AppIcons.Sort, null) },
                            onClick = { menuOpen = false; sortOpen = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.cd_layout)) },
                            leadingIcon = { Icon(AppIcons.GridView, null) },
                            onClick = { menuOpen = false; layoutOpen = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.playlists_title)) },
                            leadingIcon = { Icon(AppIcons.PlaylistPlay, null) },
                            onClick = { menuOpen = false; onOpenPlaylists() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.qq_title)) },
                            leadingIcon = { Icon(AppIcons.AutoAwesomeMotion, null) },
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
                        LibraryLayout.entries.filter { it != LibraryLayout.FOLDERS }.forEach { layout ->
                            DropdownMenuItem(
                                text = { Text(stringResource(layout.labelRes())) },
                                trailingIcon = { if (ready.layout == layout) Icon(AppIcons.Check, null) },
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
            is LibraryUiState.Ready -> LibraryContent(
                s, viewModel, searching || s.query.filter.text.isNotEmpty(), onOpenDetails, onPlay,
                selected = if (selecting) selectedIds else null,
                onToggle = { v -> selectedIds = if (v.id in selectedIds) selectedIds - v.id else selectedIds + v.id },
                onStartSelect = { v -> selecting = true; selectedIds = selectedIds + v.id },
            )
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = selecting,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
    ) {
        SelectionBar(
            videos = selectedVideos,
            onPlay = { list -> onPlay(list, 0); endSelection() },
            onDone = endSelection,
            modifier = Modifier.padding(bottom = LocalBottomInset.current + 8.dp),
        )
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
    selected: Set<Long>?,
    onToggle: (LibraryVideo) -> Unit,
    onStartSelect: (LibraryVideo) -> Unit,
) {
    val p = LocalPalette.current
    val sheet = LocalVideoActions.current
    // While picking, a long press ticks too, and the actions sheet stays closed.
    val actions: (LibraryVideo) -> Unit = { v -> if (selected != null) onToggle(v) else onStartSelect(v) }
    val bottom = LocalBottomInset.current + 16.dp + if (selected != null) 76.dp else 0.dp
    Column(Modifier.fillMaxSize()) {
        if (s.partial) PartialAccessBanner()
        if (showSearch) {
            OutlinedTextField(
                value = s.query.filter.text,
                onValueChange = vm::setText,
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(AppIcons.Search, null) },
                trailingIcon = {
                    if (s.query.filter.text.isNotEmpty()) {
                        IconButton(onClick = { vm.setText("") }) { Icon(AppIcons.Clear, stringResource(R.string.cd_clear)) }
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
                PillChip(stringResource(R.string.library_filter_all), selected = s.query.filter.activeCount == 0 && !s.byFolders, onClick = vm::showAll)
            }
            item {
                PillChip(stringResource(R.string.library_by_folders), selected = s.byFolders, onClick = { vm.setByFolders(!s.byFolders) })
            }
            items(QuickFilter.entries.toList()) { f ->
                PillChip(stringResource(f.labelRes()), selected = f in s.active, onClick = { vm.toggle(f) })
            }
            s.query.filter.folders.firstOrNull()?.let { folder ->
                item {
                    PillChip(
                        folder.ifEmpty { stringResource(R.string.library_no_folder) },
                        selected = true, onClick = { vm.setFolder(null) }, leading = AppIcons.Clear,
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
        s.openFolder?.let { folder -> OpenFolderBar(folder, onBack = { vm.openFolder(null) }) }
        if (s.videos.isEmpty()) {
            if (s.scanning) {
                LoadingState(label = stringResource(R.string.library_scanning))
            } else if (s.total == 0) {
                MessageState(
                    icon = AppIcons.GridView,
                    title = stringResource(R.string.library_empty_title),
                    body = stringResource(R.string.library_empty_body),
                )
            } else {
                MessageState(
                    icon = AppIcons.FilterAltOff,
                    title = stringResource(R.string.library_no_match_title),
                    body = stringResource(R.string.library_no_match_body),
                    primaryLabel = stringResource(R.string.library_clear_filters),
                    onPrimary = vm::clearFilters,
                )
            }
            return@Column
        }
        val play: (Int) -> Unit = { i -> if (selected != null) onToggle(s.videos[i]) else onPlay(s.videos, i) }
        if (s.byFolders && s.openFolder == null) {
            FolderGrid(s.folders, bottom, onOpen = { vm.openFolder(it.key) })
            return@Column
        }
        when (s.layout) {
            LibraryLayout.GRID, LibraryLayout.FOLDERS -> VideoGrid(s.videos, minWidth = 168, aspect = 16f / 9f, showMeta = true, bottom, play, actions, selected, sheet)
            LibraryLayout.POSTERS -> VideoGrid(s.videos, minWidth = 120, aspect = 2f / 3f, showMeta = false, bottom, play, actions, selected, sheet)
            LibraryLayout.LIST, LibraryLayout.COMPACT -> LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = bottom)) {
                items(s.videos.size, key = { s.videos[it].id }) { i ->
                    val v = s.videos[i]
                    VideoRow(
                        v, onClick = { play(i) }, onLongClick = { actions(v) },
                        compact = s.layout == LibraryLayout.COMPACT, onMore = { sheet(v) },
                        selected = selected?.let { v.id in it },
                    )
                }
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
    selected: Set<Long>?,
    onSheet: (LibraryVideo) -> Unit = {},
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minWidth.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(videos.size, key = { videos[it].id }) { i ->
            val v = videos[i]
            VideoCard(v, onClick = { onPlay(i) }, onLongClick = { onMore(v) }, aspect = aspect, showMeta = showMeta, selected = selected?.let { v.id in it }, onMore = { onSheet(v) })
        }
    }
}

/**
 * The library as folders, the way a phone's gallery shows them: Camera, Screen recordings,
 * Downloads, WhatsApp and so on, each with its newest video as the cover and how many it holds.
 */
@Composable
private fun FolderGrid(folders: List<FolderSummary>, bottom: Dp, onOpen: (FolderSummary) -> Unit) {
    val p = LocalPalette.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(folders, key = { it.key }) { folder ->
            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val label = folderLabel(folder)
            Column(
                Modifier
                    .liquidPress(press, pressedScale = 0.97f)
                    .clickable(interactionSource = press, indication = null, onClickLabel = label) { onOpen(folder) },
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp))) {
                    VideoThumbnail(folder.cover.uri, folder.cover.posterFrameMs(), Modifier.fillMaxSize())
                    Box(
                        Modifier.align(Alignment.BottomStart).padding(8.dp).size(32.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(folderIcon(folder.kind), null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(17.dp))
                    }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall, color = p.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                )
                Text(
                    pluralStringResource(R.plurals.video_count, folder.count, folder.count),
                    style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}

/** Above an open folder: a back button on glass, the folder's name and how many videos it holds. */
@Composable
private fun OpenFolderBar(folder: FolderSummary, onBack: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.parallax.player.ui.components.glass.GlassBackButton(onBack)
        Column(Modifier.weight(1f)) {
            Text(folderLabel(folder), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pluralStringResource(R.plurals.video_count, folder.count, folder.count), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }
}

@Composable
private fun folderLabel(folder: FolderSummary): String {
    val base = when (folder.kind) {
        FolderKind.CAMERA -> stringResource(R.string.folder_camera)
        FolderKind.SCREEN_RECORDINGS -> stringResource(R.string.folder_screen_recordings)
        FolderKind.DOWNLOADS -> stringResource(R.string.folder_downloads)
        FolderKind.WHATSAPP -> stringResource(R.string.folder_whatsapp)
        FolderKind.WHATSAPP_BUSINESS -> stringResource(R.string.folder_whatsapp_business)
        FolderKind.TELEGRAM -> stringResource(R.string.folder_telegram)
        FolderKind.TIKTOK -> stringResource(R.string.folder_tiktok)
        FolderKind.INSTAGRAM -> stringResource(R.string.folder_instagram)
        FolderKind.SNAPCHAT -> stringResource(R.string.folder_snapchat)
        FolderKind.MOVIES -> stringResource(R.string.folder_movies)
        FolderKind.OTHER -> folder.name.ifBlank { stringResource(R.string.library_no_folder) }
    }
    return if (folder.sent) stringResource(R.string.folder_sent, base) else base
}

private fun folderIcon(kind: FolderKind) = when (kind) {
    FolderKind.CAMERA -> AppIcons.Camera
    FolderKind.SCREEN_RECORDINGS -> AppIcons.ScreenRecord
    FolderKind.DOWNLOADS -> AppIcons.DownloadSimple
    FolderKind.WHATSAPP, FolderKind.WHATSAPP_BUSINESS, FolderKind.TELEGRAM, FolderKind.SNAPCHAT, FolderKind.INSTAGRAM -> AppIcons.ChatCircle
    FolderKind.TIKTOK -> AppIcons.MusicNotes
    FolderKind.MOVIES -> AppIcons.Movie
    FolderKind.OTHER -> AppIcons.Folder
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

@Composable
private fun SelectionHeader(count: Int, allSelected: Boolean, onSelectAll: (Boolean) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onDone) {
            Icon(AppIcons.Clear, stringResource(R.string.select_done), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
        }
        Text(
            if (count == 0) stringResource(R.string.select_title) else pluralStringResource(R.plurals.select_count, count, count),
            style = MaterialTheme.typography.titleLarge, color = p.textPrimary,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        TextButton(onClick = { onSelectAll(!allSelected) }) {
            Text(stringResource(if (allSelected) R.string.select_none else R.string.select_all), color = p.textPrimary)
        }
    }
}

/**
 * What can be done with the picked videos. Delete goes through the system's own confirmation and
 * moves them to the system trash (Android 11 and newer), as for one video.
 */
@Composable
private fun SelectionBar(
    videos: List<LibraryVideo>,
    onPlay: (List<LibraryVideo>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val handlers = com.parallax.player.ui.components.LocalVideoActionHandlers.current
    val trash = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) { handlers?.onTrashed?.invoke(); onDone() }
    }
    val enabled = videos.isNotEmpty()
    val allFavorite = enabled && videos.all { it.facts.favorite }
    Row(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .glassSurface(p, RoundedCornerShape(30.dp), elevation = 12.dp)
            .height(64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val slot = Modifier.weight(1f)
        SelectAction(AppIcons.PlayArrow, stringResource(R.string.select_play), enabled, slot) { onPlay(videos) }
        SelectAction(AppIcons.PlaylistAdd, stringResource(R.string.select_queue), enabled, slot) {
            handlers?.addAllToQueue?.invoke(videos); onDone()
        }
        SelectAction(
            if (allFavorite) AppIcons.Favorite else AppIcons.FavoriteBorder,
            stringResource(if (allFavorite) R.string.select_unfavorite else R.string.select_favorite), enabled, slot,
        ) { handlers?.setFavoriteAll?.invoke(videos, !allFavorite); onDone() }
        SelectAction(AppIcons.Share, stringResource(R.string.cd_share), enabled, slot) {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"
                putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(videos.map { it.uri }))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(send, context.getString(R.string.select_share_title)))
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            SelectAction(AppIcons.Delete, stringResource(R.string.action_delete), enabled, slot, tint = p.danger) {
                val request = android.provider.MediaStore.createTrashRequest(context.contentResolver, videos.map { it.uri }, true)
                trash.launch(androidx.activity.result.IntentSenderRequest.Builder(request.intentSender).build())
            }
        }
    }
}

@Composable
private fun SelectAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    tint: androidx.compose.ui.graphics.Color = LocalPalette.current.textPrimary,
    onClick: () -> Unit,
) {
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier
            .liquidPress(press, pressedScale = 1.12f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = press, indication = androidx.compose.material3.ripple(), enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val c = if (enabled) tint else tint.copy(alpha = 0.35f)
        Icon(icon, null, tint = c, modifier = Modifier.size(IconSizes.Medium))
        Text(label, style = MaterialTheme.typography.labelSmall, color = c, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
    }
}
