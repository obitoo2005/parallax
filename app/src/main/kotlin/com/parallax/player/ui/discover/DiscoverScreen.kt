package com.parallax.player.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import com.parallax.player.ui.components.DurationBadge
import com.parallax.player.ui.components.LocalBottomInset
import com.parallax.player.ui.components.LocalVideoActions
import com.parallax.player.ui.components.OverlayCircleButton
import com.parallax.player.ui.components.PillChip
import com.parallax.player.ui.theme.IconSizes
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.discover.SectionKind
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.components.ErrorState
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.LocalAccessActions
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.NoAccessState
import com.parallax.player.ui.components.PartialAccessBanner
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.components.posterFrameMs
import com.parallax.player.ui.theme.LocalPalette

/** The four views of Discover; each shows the sections that fit it. */
private enum class DiscoverView(val label: Int, val kinds: Set<SectionKind>?) {
    ALL(R.string.discover_view_all, null),
    CONTINUE(R.string.discover_view_continue, setOf(SectionKind.CONTINUE, SectionKind.RECENTLY_WATCHED)),
    NEW(R.string.discover_view_new, setOf(SectionKind.RECENTLY_ADDED, SectionKind.THIS_WEEK, SectionKind.NEVER_OPENED)),
    HIGHLIGHTS(R.string.discover_view_highlights, setOf(SectionKind.FAVORITES, SectionKind.MOST_REPLAYED, SectionKind.ON_THIS_DAY, SectionKind.TIME_CAPSULE, SectionKind.FORGOTTEN)),
}

@Composable
fun DiscoverScreen(
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onOpenTeleport: () -> Unit,
    onOpenLibrary: () -> Unit = {},
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val p = LocalPalette.current
    val launchSearch = com.parallax.player.ui.components.LocalCommandLauncher.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_last_player_mark), null, tint = p.textPrimary, modifier = Modifier.size(26.dp))
            Text(
                stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = p.textPrimary,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            IconButton(onClick = launchSearch) {
                Icon(Icons.Rounded.Search, stringResource(R.string.cd_command_palette), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
            }
            IconButton(onClick = onOpenTeleport) {
                Icon(Icons.Rounded.TravelExplore, stringResource(R.string.teleport_title), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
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
            is DiscoverUiState.Ready -> DiscoverContent(s, onOpenDetails, onPlay, onOpenLibrary)
        }
    }
}

@Composable
private fun DiscoverContent(
    state: DiscoverUiState.Ready,
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val p = LocalPalette.current
    val openActions = LocalVideoActions.current
    var view by rememberSaveable { mutableStateOf(DiscoverView.ALL) }
    val rows = remember(state.rows, view) { view.kinds?.let { k -> state.rows.filter { it.kind in k } } ?: state.rows }
    val heroes = remember(state.rows, state.hero) {
        state.rows.firstOrNull { it.kind == SectionKind.CONTINUE }?.videos?.take(5)?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(state.hero ?: state.rows.firstOrNull()?.videos?.firstOrNull())
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalBottomInset.current + 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DiscoverView.entries.toList()) { v -> PillChip(stringResource(v.label), selected = v == view, onClick = { view = v }) }
            }
        }
        if (state.partial) item { PartialAccessBanner() }
        if (heroes.isNotEmpty() && (view == DiscoverView.ALL || view == DiscoverView.CONTINUE)) {
            item { HeroPager(heroes, onPlay = { i -> onPlay(heroes, i) }, onMore = openActions) }
        }
        items(rows, key = { it.kind.name }) { row ->
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenLibrary).padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(row.kind.titleRes()), style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
                }
                Spacer(Modifier.height(8.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(row.videos.size, key = { row.videos[it].id }) { i ->
                        val v = row.videos[i]
                        Tile(v, onClick = { onPlay(row.videos, i) }, onMore = { openActions(v) })
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.discover_view_empty), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        item {
            Text(
                pluralStringResource(R.plurals.discover_library_count, state.total, state.total),
                style = MaterialTheme.typography.labelMedium,
                color = p.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun HeroPager(videos: List<LibraryVideo>, onPlay: (Int) -> Unit, onMore: (LibraryVideo) -> Unit) {
    val p = LocalPalette.current
    val pager = rememberPagerState { videos.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            pager,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            Hero(videos[page], onPlay = { onPlay(page) }, onMore = { onMore(videos[page]) })
        }
        if (videos.size > 1) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(videos.size) { i ->
                    Box(
                        Modifier.size(6.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) p.textPrimary else p.textPrimary.copy(alpha = 0.22f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun Hero(video: LibraryVideo, onPlay: () -> Unit, onMore: () -> Unit) {
    val f = video.facts
    val resuming = f.positionMs > 0 && !f.completed
    val fraction = if (resuming && (f.durationMs ?: 0) > 0) (f.positionMs.toFloat() / f.durationMs!!).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 900.dp)
            .aspectRatio(1.12f)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onPlay),
    ) {
        VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        OverlayCircleButton(
            Icons.Rounded.PlayArrow, stringResource(R.string.action_play), size = 64.dp, iconSize = 34.dp,
            onClick = onPlay, modifier = Modifier.align(Alignment.Center),
        )
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (resuming) R.string.hero_continue_watching else R.string.hero_newest_title),
                    style = MaterialTheme.typography.titleLarge, color = Color.White,
                )
                Text(
                    if (resuming) stringResource(R.string.hero_title_percent, video.title, (fraction * 100).toInt())
                    else listOf(video.title, Formatters.duration(f.durationMs)).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (resuming) {
                    Box(Modifier.padding(top = 12.dp).fillMaxWidth(0.72f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Color.White))
                    }
                }
            }
            OverlayCircleButton(Icons.Rounded.MoreHoriz, stringResource(R.string.sheet_more), size = 32.dp, iconSize = 18.dp, onClick = onMore)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(video: LibraryVideo, onClick: () -> Unit, onMore: () -> Unit) {
    Box(
        Modifier
            .width(124.dp)
            .aspectRatio(0.92f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onMore),
    ) {
        VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
        OverlayCircleButton(
            Icons.Rounded.MoreHoriz, stringResource(R.string.sheet_more), size = 24.dp, iconSize = 14.dp,
            onClick = onMore, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        )
        video.facts.durationMs?.let {
            DurationBadge(Formatters.duration(it), Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
    }
}

private fun SectionKind.titleRes(): Int = when (this) {
    SectionKind.CONTINUE -> R.string.section_continue
    SectionKind.RECENTLY_ADDED -> R.string.section_recently_added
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

private fun SectionKind.subtitleRes(): Int = when (this) {
    SectionKind.CONTINUE -> R.string.section_continue_sub
    SectionKind.RECENTLY_ADDED -> R.string.section_recently_added_sub
    SectionKind.ON_THIS_DAY -> R.string.section_on_this_day_sub
    SectionKind.THIS_WEEK -> R.string.section_this_week_sub
    SectionKind.RECENTLY_WATCHED -> R.string.section_recently_watched_sub
    SectionKind.NEVER_OPENED -> R.string.section_never_opened_sub
    SectionKind.QUICK_WATCHES -> R.string.section_quick_watches_sub
    SectionKind.LONG_FORM -> R.string.section_long_form_sub
    SectionKind.FORGOTTEN -> R.string.section_forgotten_sub
    SectionKind.MOST_REPLAYED -> R.string.section_most_replayed_sub
    SectionKind.FAVORITES -> R.string.section_favorites_sub
    SectionKind.TIME_CAPSULE -> R.string.section_time_capsule_sub
}
