package com.parallax.player.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.R
import com.parallax.player.data.db.MomentEntity
import com.parallax.player.data.repo.LibraryRepository
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.data.repo.MomentsRepository
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import com.parallax.player.ui.feedback.LocalFeedback
import com.parallax.player.ui.theme.LocalPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The same actions are available from Discover, the cover, and every Library layout. */
@HiltViewModel
class VideoActionsViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val controller: PlayerController,
    private val moments: MomentsRepository,
) : ViewModel() {
    // A menu must not create an ExoPlayer just to check whether a queue exists.
    val hasQueue = controller.state.map { it.queueSize > 0 }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), controller.state.value.queueSize > 0,
    )

    fun enqueue(video: LibraryVideo, next: Boolean) {
        controller.addToQueue(QueueEntry(video.uri, video.title, video.id), next)
    }

    fun favorite(video: LibraryVideo) {
        viewModelScope.launch { library.setFavorite(video.id, !video.facts.favorite) }
    }

    fun rename(video: LibraryVideo, title: String?) {
        viewModelScope.launch { library.setCustomTitle(video.id, title?.trim()) }
    }

    fun hide(video: LibraryVideo) {
        viewModelScope.launch { library.setHidden(video.id, true) }
    }

    fun bookmark(video: LibraryVideo, onSaved: () -> Unit) {
        val position = when {
            controller.state.value.videoId == video.id -> controller.positionNow().coerceAtLeast(0)
            video.facts.completed -> 0L
            else -> video.facts.positionMs.coerceAtLeast(0)
        }
        viewModelScope.launch {
            moments.create(
                MomentEntity(
                    videoId = video.id, videoUri = video.uri.toString(), videoTitle = video.title,
                    startMs = position, title = video.title, color = 0xFFFAF6F3.toInt(),
                    createdAtMs = System.currentTimeMillis(),
                ),
                screenshot = null,
            )
            onSaved()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoActions(
    video: LibraryVideo,
    onPlay: () -> Unit,
    onOpenDetails: (Long) -> Unit,
    onDismiss: () -> Unit,
    vm: VideoActionsViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    val feedback = LocalFeedback.current
    val context = LocalContext.current
    val app = context.applicationContext
    val hasQueue by vm.hasQueue.collectAsStateWithLifecycle()
    var rename by remember(video.id) { mutableStateOf(false) }
    var hide by remember(video.id) { mutableStateOf(false) }
    fun notify(message: Int) = Toast.makeText(app, message, Toast.LENGTH_SHORT).show()

    if (rename) {
        var title by remember(video.id) { mutableStateOf(video.title) }
        AlertDialog(
            onDismissRequest = { rename = false },
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, singleLine = true)
                    Text(stringResource(R.string.rename_note), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.rename(video, title); feedback.confirm(); onDismiss() }, enabled = title.isNotBlank()) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.rename(video, null); onDismiss() }) { Text(stringResource(R.string.rename_reset)) }
            },
        )
        return
    }
    if (hide) {
        AlertDialog(
            onDismissRequest = { hide = false },
            title = { Text(stringResource(R.string.hide_title)) },
            text = { Text(stringResource(R.string.hide_body)) },
            confirmButton = {
                TextButton(onClick = { vm.hide(video); feedback.confirm(); onDismiss() }) {
                    Text(stringResource(R.string.action_hide), color = p.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { hide = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.background, contentColor = p.textPrimary,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                VideoThumbnail(video.uri, video.posterFrameMs(), Modifier.width(76.dp).aspectRatio(1.6f).clip(RoundedCornerShape(10.dp)))
                Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp))
            }
            // Existing addToQueue starts playback when the queue is empty. Label that honestly.
            if (hasQueue) {
                SheetAction(Icons.Outlined.SkipNext, R.string.lp_play_next) {
                    vm.enqueue(video, true); notify(R.string.lp_added_queue); onDismiss()
                }
                SheetAction(Icons.AutoMirrored.Outlined.PlaylistAdd, R.string.lp_add_queue) {
                    vm.enqueue(video, false); notify(R.string.lp_added_queue); onDismiss()
                }
            } else {
                SheetAction(Icons.Outlined.PlayArrow, R.string.action_play) { onDismiss(); onPlay() }
            }
            SheetAction(
                if (video.facts.favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                if (video.facts.favorite) R.string.cd_unfavorite else R.string.cd_favorite,
            ) {
                feedback.toggle(!video.facts.favorite); vm.favorite(video); onDismiss()
            }
            SheetAction(Icons.Outlined.BookmarkBorder, R.string.lp_save_moment) {
                vm.bookmark(video) { notify(R.string.moment_saved) }; onDismiss()
            }
            SheetAction(Icons.Outlined.Share, R.string.cd_share) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = video.entity.mimeType ?: "video/*"
                    putExtra(Intent.EXTRA_STREAM, video.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(Intent.createChooser(share, context.getString(R.string.share_title))) }
                    .onFailure { notify(R.string.lp_share_error) }
                onDismiss()
            }
            SheetAction(Icons.Outlined.Edit, R.string.cd_rename) { rename = true }
            SheetAction(Icons.Outlined.Info, R.string.lp_file_info) { onDismiss(); onOpenDetails(video.id) }
            HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 6.dp))
            SheetAction(Icons.Outlined.VisibilityOff, R.string.cd_hide, danger = true) { hide = true }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: Int, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ink = if (danger) p.danger else p.textPrimary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(23.dp))
        Text(stringResource(label), color = ink, style = MaterialTheme.typography.titleSmall)
    }
}
