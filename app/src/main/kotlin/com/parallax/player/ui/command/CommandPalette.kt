package com.parallax.player.ui.command

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parallax.player.R
import com.parallax.player.ui.components.glass.GrabHandle
import com.parallax.player.ui.components.glass.OutlinedTextField
import com.parallax.player.ui.theme.AppIcons
import com.parallax.player.ui.theme.LocalBackdrop
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
import com.parallax.player.ui.theme.glassSurface

/**
 * The command palette: type what you want ("play the longest unwatched video",
 * "show 4K videos from last month", "theme midnight"). Parsing is deterministic and offline.
 *
 * It rises over the app as a frosted pane of glass, as the actions sheet does, with the keyboard
 * open and a list of suggestions; the arrow on a suggestion puts it in the box to change first.
 */
@Composable
fun CommandPalette(visible: Boolean, onRun: (String) -> Unit, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf("") }
    val examples = stringArrayResource(R.array.command_examples)
    val close = { keyboard?.hide(); onDismiss() }
    fun submit(value: String) {
        if (value.isNotBlank()) { onRun(value); close() }
    }
    if (visible) BackHandler(onBack = close)
    LaunchedEffect(visible) { if (!visible) text = "" }

    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(if (reduce) 0 else 220)), exit = fadeOut(tween(if (reduce) 0 else 200))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (p.isLight) 0.24f else 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
            )
        }
        AnimatedVisibility(
            visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (reduce) fadeIn(tween(0)) else slideInVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it } + fadeIn(tween(120)),
            exit = if (reduce) fadeOut(tween(0)) else slideOutVertically(spring(dampingRatio = 1f, stiffness = 600f)) { it } + fadeOut(tween(160, delayMillis = 60)),
        ) {
            val focus = remember { FocusRequester() }
            var dragged by remember { mutableFloatStateOf(0f) }
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .glassSurface(p, RoundedCornerShape(30.dp), blur = 28.dp, elevation = 24.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (dragged > 120f) close(); dragged = 0f },
                            onDragCancel = { dragged = 0f },
                        ) { _, dy -> dragged = (dragged + dy).coerceAtLeast(0f) }
                    }
                    .padding(bottom = 10.dp),
            ) {
                GrabHandle()
                // The box sits on the sheet's own glass, so it takes a plain light pane rather than a second blur.
                CompositionLocalProvider(LocalBackdrop provides null) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        leadingIcon = { Icon(AppIcons.Search, null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = if (text.isNotEmpty()) {
                            { IconButton(onClick = { text = "" }) { Icon(AppIcons.Clear, stringResource(R.string.cd_clear), modifier = Modifier.size(18.dp)) } }
                        } else null,
                        placeholder = { Text(stringResource(R.string.command_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit(text) }),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).focusRequester(focus),
                    )
                }
                Text(
                    stringResource(R.string.command_try),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.textSecondary,
                    modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 2.dp),
                )
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    examples.forEachIndexed { i, ex ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 58.dp, end = 18.dp), color = p.hairline)
                        Row(
                            Modifier.fillMaxWidth().clickable { submit(ex) }.padding(start = 24.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AppIcons.Search, null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
                            Text(
                                ex.replaceFirstChar { it.titlecase() },
                                style = MaterialTheme.typography.bodyLarge, color = p.textPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(start = 16.dp),
                            )
                            IconButton(onClick = { text = ex; runCatching { focus.requestFocus() } }) {
                                Icon(AppIcons.ArrowUpLeft, stringResource(R.string.command_fill, ex), tint = p.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
    }
}
