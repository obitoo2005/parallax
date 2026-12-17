package com.parallax.player.ui.moments

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.components.ScreenHeader
import com.parallax.player.ui.components.VideoThumbnail
import com.parallax.player.ui.theme.HudNumerals
import com.parallax.player.ui.theme.LocalPalette
import java.io.File

@Composable
fun MomentsScreen(onOpenPlayer: () -> Unit, viewModel: MomentsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MomentEntity?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(
            stringResource(R.string.nav_moments),
            subtitle = (state as? MomentsUiState.Ready)?.let { pluralStringResource(R.plurals.moment_count, it.total, it.total) },
        )
        when (val s = state) {
            MomentsUiState.Loading -> LoadingState()
            MomentsUiState.Empty -> MessageState(
                icon = Icons.Rounded.Bookmarks,
                title = stringResource(R.string.moments_empty_title),
                body = stringResource(R.string.moments_empty_body),
            )
            is MomentsUiState.Ready -> {
                OutlinedTextField(
                    value = s.query, onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.moments_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (s.query.isNotEmpty()) IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Rounded.Clear, stringResource(R.string.cd_clear))
                        }
                    },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (s.moments.isEmpty()) {
                    MessageState(Icons.Rounded.SearchOff, stringResource(R.string.moments_no_match_title), stringResource(R.string.moments_no_match_body))
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(148.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(s.moments, key = { it.id }) { m ->
                            MomentCard(m, onClick = { viewModel.play(m, onOpenPlayer) }, onLongClick = { editing = m })
                        }
                    }
                }
            }
        }
    }
    editing?.let { m -> EditMomentDialog(m, onSave = { viewModel.update(it); editing = null }, onDelete = { viewModel.delete(m); editing = null }, onDismiss = { editing = null }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MomentCard(m: MomentEntity, onClick: () -> Unit, onLongClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.36f).clip(RoundedCornerShape(16.dp))) {
            val shot = m.screenshotPath?.let(::File)?.takeIf { it.exists() }
            if (shot != null) {
                AsyncImage(model = shot, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                VideoThumbnail(m.videoUri.toUri(), m.startMs, Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.TopStart).padding(8.dp).width(4.dp).height(18.dp).background(Color(m.color), RoundedCornerShape(2.dp)))
            Text(
                Formatters.duration(m.startMs), style = HudNumerals, color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
            )
        }
        Text(m.title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(m.videoTitle, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall, color = p.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EditMomentDialog(m: MomentEntity, onSave: (MomentEntity) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(m.title) }
    var note by remember { mutableStateOf(m.note) }
    var tags by remember { mutableStateOf(m.tags) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.moment_delete_title)) },
            text = { Text(stringResource(R.string.moment_delete_body)) },
            confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.moment_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.moment_field_title)) }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.moment_field_note)) }, minLines = 2)
                OutlinedTextField(tags, { tags = it }, label = { Text(stringResource(R.string.moment_field_tags)) }, singleLine = true)
                m.subtitleExcerpt?.let { Text(stringResource(R.string.moment_excerpt, it), style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(m.copy(title = title.ifBlank { m.title }, note = note, tags = tags)) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.action_delete)) } },
    )
}
