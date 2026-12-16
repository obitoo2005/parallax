package com.parallax.player.ui.timemachine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.data.db.CheckpointEntity
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.playback.PlaybackUiState
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.TimeMachine
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.components.MessageState
import com.parallax.player.ui.theme.LocalPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

data class CheckpointRow(val entity: CheckpointEntity, val count: Int?)

@HiltViewModel
class TimeMachineViewModel @Inject constructor(
    db: ParallaxDatabase,
    private val controller: PlayerController,
) : ViewModel() {
    private val dao = db.checkpointDao()
    val playback: StateFlow<PlaybackUiState> = controller.state
    val message = MutableStateFlow<Int?>(null)

    val rows: StateFlow<List<CheckpointRow>?> = dao.observeAll()
        .map { list -> list.map { CheckpointRow(it, TimeMachine.decode(it.queueJson)?.size) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveNow() {
        message.value = if (controller.saveCheckpoint(manual = true)) R.string.tm_saved else R.string.tm_nothing_playing
    }

    fun restore(id: Long, onDone: () -> Unit) = viewModelScope.launch {
        if (controller.restoreCheckpoint(id)) onDone() else message.value = R.string.tm_restore_failed
    }

    fun delete(id: Long) = viewModelScope.launch { dao.delete(id) }
    fun clear() = viewModelScope.launch { dao.clear() }
}

@Composable
fun TimeMachineScreen(onBack: () -> Unit, onOpenPlayer: () -> Unit, viewModel: TimeMachineViewModel = hiltViewModel()) {
    val p = LocalPalette.current
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.tm_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = viewModel::saveNow, enabled = playback.hasMedia) {
                Icon(Icons.Rounded.BookmarkAdd, stringResource(R.string.tm_save), tint = if (playback.hasMedia) p.textPrimary else p.textSecondary)
            }
        }
        Text(stringResource(R.string.tm_body), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
        message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = p.accent, modifier = Modifier.padding(16.dp, 6.dp)) }
        val list = rows
        when {
            list == null -> LoadingState()
            list.isEmpty() -> MessageState(Icons.Rounded.History, stringResource(R.string.tm_empty_title), stringResource(R.string.tm_empty_body))
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.entity.id }) { row ->
                    val e = row.entity
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                            .clickable { viewModel.restore(e.id, onOpenPlayer) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(e.label.ifBlank { stringResource(R.string.value_unknown) }, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, maxLines = 1)
                            Text(
                                listOfNotNull(
                                    format.format(Date(e.createdAtMs)),
                                    row.count?.let { pluralStringResource(R.plurals.tm_items, it, it) } ?: stringResource(R.string.tm_unreadable),
                                    stringResource(R.string.tm_at, Formatters.duration(e.positionMs)),
                                    stringResource(if (e.manual) R.string.tm_manual else R.string.tm_auto),
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                            )
                        }
                        IconButton(onClick = { viewModel.delete(e.id) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.tm_delete), tint = p.textPrimary) }
                    }
                }
            }
        }
    }
}
