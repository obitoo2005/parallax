package com.parallax.player.ui.discover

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
import androidx.compose.material3.FilledTonalButton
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
import com.parallax.player.ui.components.ScreenHeader
import com.parallax.player.ui.components.SectionHeader
import com.parallax.player.ui.components.VideoCard
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.components.posterFrameMs
import com.parallax.player.ui.theme.LocalPalette

@Composable
fun DiscoverScreen(
    onOpenDetails: (Long) -> Unit,
    onPlay: (List<LibraryVideo>, Int) -> Unit,
    onOpenTeleport: () -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.nav_discover)) {
            IconButton(onClick = onOpenTeleport) {
                Icon(Icons.Rounded.TravelExplore, stringResource(R.string.teleport_title), tint = LocalPalette.current.textPrimary)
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
            is DiscoverUiState.Ready -> DiscoverContent(s, onOpenDetails, onPlay)
        }
    }
}

@Composable
private fun DiscoverContent(state: DiscoverUiState.Ready, onOpenDetails: (Long) -> Unit, onPlay: (List<LibraryVideo>, Int) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (state.partial) item { PartialAccessBanner() }
        state.hero?.let { hero -> item { Hero(hero, onPlay = { onPlay(listOf(hero), 0) }, onDetails = { onOpenDetails(hero.id) }) } }
        item {
            Text(
                pluralStringResource(R.plurals.discover_library_count, state.total, state.total),
                style = MaterialTheme.typography.labelSmall,
                color = LocalPalette.current.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        items(state.rows, key = { it.kind.name }) { row ->
            Column {
                SectionHeader(stringResource(row.kind.titleRes()), stringResource(row.kind.subtitleRes()))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(row.videos.size, key = { row.videos[it].id }) { i ->
                        val v = row.videos[i]
                        VideoCard(v, onClick = { onPlay(row.videos, i) }, onLongClick = { onOpenDetails(v.id) }, width = 200.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(video: LibraryVideo, onPlay: () -> Unit, onDetails: () -> Unit) {
    val p = LocalPalette.current
    val resuming = video.facts.positionMs > 0 && !video.facts.completed
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .widthIn(max = 900.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onDetails),
    ) {
        VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text(
                stringResource(if (resuming) R.string.hero_continue else R.string.hero_newest),
                style = MaterialTheme.typography.labelSmall, color = p.accent,
            )
            Text(
                video.title, style = MaterialTheme.typography.headlineSmall, color = Color.White,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onPlay) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Text(
                        if (resuming) stringResource(R.string.action_resume_at, Formatters.duration(video.facts.positionMs))
                        else stringResource(R.string.action_play),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                Text(
                    Formatters.duration(video.facts.durationMs),
                    style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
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
