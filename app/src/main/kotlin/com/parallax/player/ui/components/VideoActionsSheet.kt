package com.parallax.player.ui.components

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.repo.LibraryVideo
import com.parallax.player.ui.theme.IconSizes
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
import com.parallax.player.ui.theme.glassSurface

/** Opens the actions sheet for a video, from any screen. */
val LocalVideoActions = staticCompositionLocalOf<(LibraryVideo) -> Unit> { {} }

/** Height of what floats over the bottom of the main screens (mini player, bar), so lists can scroll clear of it. */
val LocalBottomInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** The shell's video actions, for screens that act on several videos at once. */
val LocalVideoActionHandlers = staticCompositionLocalOf<VideoActionHandlers?> { null }

/** What the actions sheet can do; each entry is wired by the app shell. */
class VideoActionHandlers(
    val playNext: (LibraryVideo) -> Unit,
    val addToQueue: (LibraryVideo) -> Unit,
    val setFavorite: (LibraryVideo, Boolean) -> Unit,
    val addMoment: (LibraryVideo) -> Unit,
    val rename: (LibraryVideo, String?) -> Unit,
    val moveToPrivateSpace: (LibraryVideo) -> Unit,
    val fileInfo: (LibraryVideo) -> Unit,
    val onTrashed: () -> Unit,
    val addAllToQueue: (List<LibraryVideo>) -> Unit = { list -> list.forEach(addToQueue) },
    val setFavoriteAll: (List<LibraryVideo>, Boolean) -> Unit = { list, on -> list.forEach { setFavorite(it, on) } },
)

/** "480p • 156 MB", from what the file reports. */
@Composable
fun videoSubtitle(v: LibraryVideo): String = listOfNotNull(
    Formatters.resolutionLabel(v.facts.displayWidth, v.facts.displayHeight),
    v.facts.sizeBytes?.let { Formatters.bytes(it) },
).joinToString(" • ")

/**
 * The frosted sheet of actions for one video. It slides up over the app, which the shell blurs
 * behind it. Delete moves the file to the system trash on Android 11 and newer, after the
 * system's own confirmation; it is not offered on older versions.
 */
@Composable
fun VideoActionsSheet(video: LibraryVideo?, onDismiss: () -> Unit, handlers: VideoActionHandlers) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val context = LocalContext.current
    var renaming by remember { mutableStateOf<LibraryVideo?>(null) }
    var last by remember { mutableStateOf<LibraryVideo?>(null) }
    if (video != null) last = video
    val trash = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) handlers.onTrashed()
    }
    if (video != null) BackHandler(onBack = onDismiss)

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(video != null, enter = fadeIn(tween(if (reduce) 0 else 200)), exit = fadeOut(tween(if (reduce) 0 else 180))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (p.isLight) 0.18f else 0.40f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            )
        }
        AnimatedVisibility(
            video != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(if (reduce) 0 else 320)) { it } + fadeIn(tween(if (reduce) 0 else 160)),
            exit = slideOutVertically(tween(if (reduce) 0 else 220)) { it } + fadeOut(tween(if (reduce) 0 else 200)),
        ) {
            val v = last ?: return@AnimatedVisibility
            var dragged by remember { mutableStateOf(0f) }
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .glassSurface(p, RoundedCornerShape(30.dp), blur = 22.dp, elevation = 24.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (dragged > 120f) onDismiss(); dragged = 0f },
                            onDragCancel = { dragged = 0f },
                        ) { _, dy -> dragged = (dragged + dy).coerceAtLeast(0f) }
                    }
                    .padding(bottom = 8.dp),
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.textSecondary.copy(alpha = 0.4f)))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    VideoThumbnail(v.uri, v.posterFrameMs(), Modifier.width(72.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(v.title, style = MaterialTheme.typography.titleMedium, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(videoSubtitle(v), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                }
                val favorite = v.state?.favorite == true
                ActionRow(Icons.Outlined.PlayArrow, stringResource(R.string.sheet_play_next)) { handlers.playNext(v); onDismiss() }
                ActionRow(Icons.AutoMirrored.Outlined.PlaylistAdd, stringResource(R.string.sheet_add_queue)) { handlers.addToQueue(v); onDismiss() }
                ActionRow(
                    if (favorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    stringResource(if (favorite) R.string.sheet_remove_favorite else R.string.sheet_add_favorite),
                ) { handlers.setFavorite(v, !favorite); onDismiss() }
                ActionRow(Icons.Outlined.BookmarkBorder, stringResource(R.string.sheet_add_moment)) { handlers.addMoment(v); onDismiss() }
                ActionRow(Icons.Outlined.Share, stringResource(R.string.cd_share)) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = v.facts.mimeType ?: "video/*"
                        putExtra(Intent.EXTRA_STREAM, v.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_title)))
                    onDismiss()
                }
                ActionRow(Icons.Outlined.Edit, stringResource(R.string.cd_rename)) { renaming = v; onDismiss() }
                ActionRow(Icons.Outlined.Lock, stringResource(R.string.sheet_private_space)) { handlers.moveToPrivateSpace(v); onDismiss() }
                ActionRow(Icons.Outlined.Info, stringResource(R.string.sheet_file_info)) { handlers.fileInfo(v); onDismiss() }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = p.hairline)
                    ActionRow(Icons.Outlined.Delete, stringResource(R.string.action_delete), tint = p.danger) {
                        val request = MediaStore.createTrashRequest(context.contentResolver, listOf(v.uri), true)
                        trash.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        onDismiss()
                    }
                }
            }
        }
    }

    renaming?.let { v ->
        var text by remember(v.id) { mutableStateOf(v.state?.customTitle ?: v.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = p.surface,
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(text, { text = it }, singleLine = true)
                    Text(stringResource(R.string.rename_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                }
            },
            confirmButton = { TextButton(onClick = { handlers.rename(v, text); renaming = null }) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { handlers.rename(v, null); renaming = null }) { Text(stringResource(R.string.rename_reset)) } },
        )
    }
}

@Composable
private fun ActionRow(icon: ImageVector, label: String, tint: Color = LocalPalette.current.textPrimary, iconSize: Dp = IconSizes.Medium, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint, modifier = Modifier.padding(start = 18.dp))
    }
}
