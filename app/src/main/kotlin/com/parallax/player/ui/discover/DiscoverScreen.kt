package com.parallax.player.ui.discover

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.discover.SectionKind
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.*
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion

private enum class Shelf(val label: Int, val tip: Int, vararg val kinds: SectionKind) {
    DISCOVER(R.string.nav_discover, R.string.discover_empty_body),
    CONTINUE(R.string.section_continue, R.string.lp_continue_tip, SectionKind.CONTINUE),
    NEW(R.string.lp_new, R.string.lp_new_tip, SectionKind.RECENTLY_ADDED, SectionKind.THIS_WEEK),
    HIGHLIGHTS(
        R.string.lp_highlights, R.string.lp_highlights_tip, SectionKind.FAVORITES, SectionKind.MOST_REPLAYED,
        SectionKind.ON_THIS_DAY, SectionKind.TIME_CAPSULE, SectionKind.FORGOTTEN,
    ),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onOpenTeleport: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val launch = LocalCommandLauncher.current
    var showActivity by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LibraryVideo?>(null) }
    var expandedRow by remember { mutableStateOf<DiscoverRow?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_last_player_mark), null, tint = p.textPrimary, modifier = Modifier.size(30.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = p.textPrimary,
                modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconButton(onClick = launch) {
                Icon(Icons.Outlined.Search, stringResource(R.string.cd_command_palette), tint = p.textPrimary)
            }
            IconButton(onClick = { showActivity = true }) {
                Icon(Icons.Outlined.Notifications, stringResource(R.string.lp_activity), tint = p.textPrimary)
            }
        }
        when (val s = state) {
            DiscoverUiState.Loading -> LoadingState()
            DiscoverUiState.NoAccess -> NoAccessState()
            is DiscoverUiState.Failed -> ErrorState(s.message, onRetry = LocalAccessActions.current.requestAccess)
            is DiscoverUiState.Empty -> if (s.scanning) {
                LoadingState(label = stringResource(R.string.library_scanning))
            } else {
                Column {
                    if (s.partial) PartialAccessBanner()
                    MessageState(
                        icon = Icons.Rounded.Movie,
                        title = stringResource(R.string.discover_empty_title),
                        body = stringResource(R.string.discover_empty_body),
                        primaryLabel = stringResource(R.string.access_open_file),
                        onPrimary = LocalAccessActions.current.openFile,
                    )
                }
            }
            is DiscoverUiState.Ready -> DiscoverContent(s, onPlay, onMore = { selected = it }, onExpand = { expandedRow = it })
        }
    }
    if (showActivity || expandedRow != null) {
        val row = expandedRow
        val rows = (state as? DiscoverUiState.Ready)?.rows.orEmpty()
        val clips = row?.videos ?: rows.filter { it.kind == SectionKind.RECENTLY_ADDED || it.kind == SectionKind.RECENTLY_WATCHED }
            .flatMap { it.videos }.distinctBy { it.id }
            .sortedByDescending { maxOf(it.facts.dateAddedMs, it.facts.lastWatchedMs ?: 0L) }.take(12)
        fun dismiss() { showActivity = false; expandedRow = null }
        ModalBottomSheet(onDismissRequest = { dismiss() }, containerColor = p.background) {
            LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                item {
                    Text(stringResource(row?.kind?.titleRes() ?: R.string.lp_activity), style = MaterialTheme.typography.headlineSmall,
                        color = p.textPrimary, modifier = Modifier.padding(horizontal = 20.dp))
                    if (row == null) TextButton(onClick = { dismiss(); onOpenTeleport() }, modifier = Modifier.padding(start = 8.dp)) {
                        Icon(Icons.Rounded.TravelExplore, null)
                        Text(stringResource(R.string.teleport_title), modifier = Modifier.padding(start = 8.dp))
                    }
                    if (clips.isEmpty()) Text(stringResource(R.string.lp_empty_activity), style = MaterialTheme.typography.bodyMedium,
                        color = p.textSecondary, modifier = Modifier.padding(horizontal = 20.dp))
                }
                items(clips.size, key = { clips[it].id }) { i ->
                    val video = clips[i]
                    val more = { dismiss(); selected = video }
                    VideoRow(video, onClick = { dismiss(); onPlay(clips, i) }, onLongClick = more, compact = false, onMore = more)
                }
            }
        }
    }
    selected?.let { video ->
        VideoActions(video, { onPlay(listOf(video), 0) }, onOpenDetails, onDismiss = { selected = null })
    }
}

@Composable
private fun DiscoverContent(
    state: DiscoverUiState.Ready,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onMore: (LibraryVideo) -> Unit,
    onExpand: (DiscoverRow) -> Unit,
) {
    val p = LocalPalette.current
    var shelf by rememberSaveable { mutableStateOf(Shelf.DISCOVER) }
    val rows = remember(state.rows, shelf) {
        if (shelf == Shelf.DISCOVER) state.rows.sortedBy { if (it.kind == SectionKind.RECENTLY_ADDED) 0 else 1 }
        else state.rows.filter { it.kind in shelf.kinds }
    }
    val covers = remember(state, rows, shelf) {
        val first = if (shelf == Shelf.DISCOVER) state.hero else null
        (listOfNotNull(first) + rows.mapNotNull { it.videos.firstOrNull() } + rows.flatMap { it.videos })
            .distinctBy { it.id }.take(3)
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(Shelf.entries.toList()) { item ->
            ChoicePill(stringResource(item.label), shelf == item) { shelf = item }
        }
    }
    if (covers.isEmpty()) {
        MessageState(Icons.Rounded.Movie, stringResource(R.string.lp_empty_shelf), stringResource(shelf.tip),
            primaryLabel = stringResource(R.string.nav_discover), onPrimary = { shelf = Shelf.DISCOVER })
        return
    }
    key(shelf) {
        LazyColumn(
            contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (state.partial) item { PartialAccessBanner() }
            item {
                val pager = rememberPagerState(pageCount = { covers.size })
                HorizontalPager(
                    state = pager, pageSpacing = 12.dp, contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { i ->
                    val video = covers[i]
                    val label = when {
                        video.facts.positionMs > 0 && !video.facts.completed -> R.string.lp_continue
                        i == 0 && shelf == Shelf.DISCOVER -> R.string.hero_newest
                        else -> rows.firstOrNull { r -> r.videos.any { it.id == video.id } }?.kind?.titleRes() ?: shelf.label
                    }
                    Hero(video, label, onPlay = { onPlay(listOf(video), 0) }, onMore = { onMore(video) })
                }
                if (covers.size > 1) {
                    val duration = if (LocalReduceMotion.current) 0 else 150
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                        repeat(covers.size) { index ->
                            val dot by animateColorAsState(if (index == pager.currentPage) p.textPrimary else p.textPrimary.copy(alpha = 0.24f),
                                tween(duration), label = "pageDot")
                            Box(Modifier.size(6.dp).background(dot, CircleShape))
                        }
                    }
                }
            }
            items(rows, key = { it.kind.name }) { row ->
                Column {
                    Row(
                        Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).clickable { onExpand(row) }
                            .heightIn(min = 44.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(row.kind.titleRes()), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.textPrimary)
                    }
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(row.videos.size, key = { row.videos[it].id }) { i ->
                            val video = row.videos[i]
                            VideoCard(video, onClick = { onPlay(row.videos, i) }, onLongClick = { onMore(video) },
                                width = 126.dp, aspect = 1.16f, showMeta = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(video: LibraryVideo, label: Int, onPlay: () -> Unit, onMore: () -> Unit) {
    val progress = video.facts.progressFraction.coerceIn(0f, 1f)
    val detail = if (progress > 0f) "${(progress * 100).toInt()}%" else Formatters.duration(video.facts.durationMs)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 248.dp, max = 420.dp).aspectRatio(1.11f)
            .clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = stringResource(R.string.cd_play), onClick = onPlay),
    ) {
        VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))))
        Box(Modifier.align(Alignment.Center).size(68.dp).background(Color.Black.copy(alpha = 0.53f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.44f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text("${video.title}  ·  $detail", style = MaterialTheme.typography.labelLarge,
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress > 0f) {
                    Box(Modifier.fillMaxWidth(0.92f).padding(top = 8.dp).height(5.dp).background(Color.White.copy(alpha = 0.29f), CircleShape)) {
                        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Color.White, CircleShape))
                    }
                }
            }
            IconButton(onClick = onMore) {
                Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.cd_more), tint = Color.White,
                    modifier = Modifier.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(6.dp))
            }
        }
    }
}

private fun SectionKind.titleRes(): Int = when (this) {
    SectionKind.CONTINUE -> R.string.section_continue
    SectionKind.RECENTLY_ADDED -> R.string.lp_recent
    SectionKind.ON_THIS_DAY -> R.string.section_on_this_day
    SectionKind.THIS_WEEK -> R.string.section_this_week
    SectionKind.RECENTLY_WATCHED -> R.string.section_recently_watched
    SectionKind.NEVER_OPENED -> R.string.section_never_opened
    SectionKind.QUICK_WATCHES -> R.string.section_quick_watches
    SectionKind.LONG_FORM -> R.string.section_long_form
    SectionKind.FORGOTTEN -> R.string.section_forgotten
    SectionKind.MOST_REPLAYED -> R.string.section_most_replayed
    SectionKind.FAVORITES -> R.string.section_favorites
    SectionKind.TIME_CAPSULE -> R.string.section_time_capsule
}
