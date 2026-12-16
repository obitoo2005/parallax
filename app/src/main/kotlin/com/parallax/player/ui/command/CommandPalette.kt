package com.parallax.player.ui.command

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.parallax.player.R
import com.parallax.player.ui.theme.LocalPalette

/**
 * The command palette: type what you want ("play the longest unwatched video",
 * "show 4K videos from last month", "theme midnight"). Parsing is deterministic and offline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandPalette(onRun: (String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val examples = stringArrayResource(R.array.command_examples)
    fun submit(value: String) {
        if (value.isNotBlank()) { onRun(value); onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = p.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding()) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.command_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Text(
                stringResource(R.string.command_try),
                style = MaterialTheme.typography.labelMedium,
                color = p.textSecondary,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
            examples.forEach { ex ->
                Text(
                    ex,
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.textPrimary,
                    modifier = Modifier.fillMaxWidth().clickable { submit(ex) }.padding(vertical = 10.dp),
                )
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
