package com.parallax.player.ui.components

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.parallax.core.timeline.TimeMicroscope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.parallax.core.format.Formatters
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.R
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.LocalPalette

/**
 * A frame from the video itself, read by Coil's video decoder; never a stock picture. [exact]
 * decodes the frame closest to [frameMs] instead of the nearest keyframe, which is slower.
 */
@Composable
fun VideoThumbnail(uri: Uri, frameMs: Long?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, exact: Boolean = false) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val frame = frameMs ?: 1_000L
    val request = remember(uri, frame, exact) {
        ImageRequest.Builder(ctx)
            .data(com.parallax.player.data.media.VideoFrame(uri, frame, exact))
            .crossfade(!exact)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier.background(p.surfaceRaised),
    )
}

/** Frame to show: a third of the way in for unwatched videos, the resume point otherwise. */
fun LibraryVideo.posterFrameMs(): Long? {
    val d = facts.durationMs ?: return null
    return if (facts.positionMs > 0 && !facts.completed) facts.positionMs else d / 3
}

/** The thin progress line under a thumbnail: the resume point, and faintly the watched ranges. */
fun Modifier.progressLine(fraction: Float, watched: Float, accent: Color): Modifier = drawWithContent {
    drawContent()
    if (fraction <= 0f && watched <= 0f) return@drawWithContent
    val h = 3.dp.toPx()
    val y = size.height - h
    drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, y), Size(size.width, h))
    if (watched > 0f) drawRect(accent.copy(alpha = 0.35f), Offset(0f, y), Size(size.width * watched, h))
    if (fraction > 0f) drawRect(accent, Offset(0f, y), Size(size.width * fraction, h))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoCard(
    video: LibraryVideo,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    aspect: Float = 16f / 9f,
    showMeta: Boolean = true,
    selected: Boolean? = null,
    onMore: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val base = if (width != null) modifier.width(width) else modifier
    val duration = video.facts.durationMs ?: 0L
    var scrub by remember(video.id) { mutableStateOf<Float?>(null) }
    val moreLabel = stringResource(R.string.sheet_more)
    Column(base) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(10.dp))
                .livingThumbnail(enabled = duration > 0, onClick = onClick, onLongClick = onLongClick, onScrub = { scrub = it })
                .progressLine(
                    scrub ?: video.facts.progressFraction,
                    if (scrub != null) 0f else video.facts.watchedFraction,
                    p.accent,
                ),
        ) {
            VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
            scrub?.let { f ->
                val at = TimeMicroscope.livingFrame(f, duration)
                VideoThumbnail(video.uri, at, Modifier.fillMaxSize())
                Text(
                    Formatters.duration(at), style = HudNumerals, color = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f)),
                ),
            )
            Row(
                Modifier.align(Alignment.BottomEnd).padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (video.facts.isHdr == true) Icon(Icons.Rounded.HdrOn, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(Formatters.duration(video.facts.durationMs), style = HudNumerals, color = Color.White)
            }
            if (video.facts.favorite) {
                Icon(
                    Icons.Rounded.Star, null, tint = p.accent,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(16.dp),
                )
            }
            if (onMore != null && selected == null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable(onClick = onMore)
                        .semantics { contentDescription = moreLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreVert, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (selected != null) {
                if (selected) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                SelectionMark(selected, Modifier.align(Alignment.TopStart).padding(7.dp))
            }
        }
        if (showMeta) Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
            Text(
                video.title,
                style = MaterialTheme.typography.titleSmall,
                color = p.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            val meta = listOfNotNull(
                Formatters.resolutionLabel(video.facts.displayWidth, video.facts.displayHeight),
                video.facts.folder,
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoRow(
    video: LibraryVideo,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    selected: Boolean? = null,
) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (selected != null) Modifier.semantics { this.selected = (selected == true) } else Modifier)
            .padding(start = 16.dp, end = 4.dp, top = if (compact) 6.dp else 7.dp, bottom = if (compact) 6.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!compact) {
            Box(
                Modifier.width(118.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp))
                    .progressLine(video.facts.progressFraction, video.facts.watchedFraction, Color.White),
            ) {
                VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.fillMaxSize())
                video.facts.durationMs?.let { DurationBadge(Formatters.duration(it), Modifier.align(Alignment.BottomEnd).padding(5.dp)) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                if (compact) Formatters.duration(video.facts.durationMs) else null,
                Formatters.resolutionLabel(video.facts.displayWidth, video.facts.displayHeight),
                video.facts.sizeBytes?.let { Formatters.bytes(it) },
            ).joinToString(" • ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        if (video.facts.favorite) Icon(Icons.Rounded.Favorite, null, tint = p.textPrimary, modifier = Modifier.size(14.dp))
        if (selected != null) {
            SelectionMark(selected, Modifier.padding(horizontal = 14.dp))
        } else if (onMore != null) {
            IconButton(onClick = onMore) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.sheet_more), tint = p.textPrimary, modifier = Modifier.size(IconSizes.Medium))
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String?, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        trailing?.invoke()
    }
}

/** The round tick shown on each video while picking several. */
@Composable
fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier
            .size(24.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (selected) p.accent else Color.Black.copy(alpha = 0.25f))
            .then(
                if (selected) Modifier
                else Modifier.border(1.5.dp, Color.White, androidx.compose.foundation.shape.CircleShape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = p.onAccent, modifier = Modifier.size(16.dp))
    }
}
