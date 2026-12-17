package com.parallax.player.ui.components.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.ui.theme.LocalReduceMotion
import com.parallax.player.ui.theme.glassSurface
import com.parallax.player.ui.theme.liquidPress

/*
 * The app's own text fields, chips, buttons, dialogs and sheets, in its liquid glass style, with
 * the same names and arguments as the Material ones they stand in for. A screen switches to them
 * by importing these in place of androidx.compose.material3's.
 */

/**
 * A text field on a pane of glass: a capsule for one line, a rounded block for more. A [label]
 * sits above it, as in Apple's forms. Focus lights the rim in the accent; an error in red.
 */
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    @Suppress("UNUSED_PARAMETER") shape: Shape? = null,
) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val oneLine = singleLine || (maxLines == 1)
    val fieldShape = if (oneLine && minLines <= 1) RoundedCornerShape(50) else RoundedCornerShape(18.dp)
    val ms = if (LocalReduceMotion.current) 0 else 160
    val rim by animateColorAsState(
        when {
            isError -> p.danger
            focused -> p.accent.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        tween(ms), label = "fieldRim",
    )
    val textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) p.textPrimary else p.textSecondary)
    Column(modifier) {
        if (label != null) {
            Box(Modifier.padding(start = 14.dp, bottom = 6.dp)) {
                CompositionLocalProvider(LocalContentColor provides if (isError) p.danger else p.textSecondary) {
                    ProvideTextStyle(MaterialTheme.typography.labelMedium) { label() }
                }
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            cursorBrush = SolidColor(p.accent),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            interactionSource = interaction,
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(p, fieldShape, fallbackTint = if (p.isLight) 0.9f else 0.7f)
                .border(1.5.dp, rim, fieldShape)
                .alpha(if (enabled) 1f else 0.6f),
            decorationBox = { inner ->
                Row(
                    Modifier.heightIn(min = 48.dp).padding(start = if (leadingIcon != null) 14.dp else 18.dp, end = if (trailingIcon != null) 4.dp else 18.dp),
                    verticalAlignment = if (oneLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    if (leadingIcon != null) {
                        Box(Modifier.padding(top = if (oneLine) 0.dp else 13.dp, end = 10.dp).size(22.dp), contentAlignment = Alignment.Center) {
                            CompositionLocalProvider(LocalContentColor provides p.textSecondary) { leadingIcon() }
                        }
                    }
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        if (value.isEmpty() && placeholder != null) {
                            CompositionLocalProvider(LocalContentColor provides p.textSecondary.copy(alpha = 0.8f)) {
                                ProvideTextStyle(MaterialTheme.typography.bodyLarge) { placeholder() }
                            }
                        }
                        inner()
                    }
                    if (trailingIcon != null) {
                        CompositionLocalProvider(LocalContentColor provides p.textSecondary) { trailingIcon() }
                    }
                }
            },
        )
    }
}

/** A pill to pick one option: solid in the accent when on, a faint outline when off. */
@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) = GlassPill(selected, onClick, label, modifier, enabled, leadingIcon, trailingIcon, role = Role.Checkbox)

/** A pill that does something at once, like a suggestion. */
@Composable
fun AssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) = GlassPill(false, onClick, label, modifier, enabled, leadingIcon, trailingIcon, role = Role.Button)

@Composable
fun InputChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) = GlassPill(selected, onClick, label, modifier, enabled, leadingIcon, trailingIcon, role = Role.Button)

@Composable
private fun GlassPill(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    role: Role,
) {
    val p = LocalPalette.current
    val ms = if (LocalReduceMotion.current) 0 else 160
    val bg by animateColorAsState(if (selected) p.accent else Color.Transparent, tween(ms), label = "chipBg")
    val fg by animateColorAsState(if (selected) p.onAccent else p.textPrimary, tween(ms), label = "chipFg")
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .liquidPress(press, pressedScale = 1.06f)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else p.textPrimary.copy(alpha = 0.12f), shape)
            .clickable(interactionSource = press, indication = ripple(), enabled = enabled, onClick = onClick)
            .semantics { this.selected = selected; this.role = role }
            .heightIn(min = 34.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            if (leadingIcon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { leadingIcon() }
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { label() }
            if (trailingIcon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { trailingIcon() }
        }
    }
}

/** The main action on a screen: a solid capsule in the accent. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    CapsuleButton(onClick, modifier, enabled, contentPadding, solid = true, content = content)
}

/** A secondary action: a capsule of glass. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) = CapsuleButton(onClick, modifier, enabled, contentPadding, solid = false, content = content)

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) = CapsuleButton(onClick, modifier, enabled, contentPadding, solid = false, content = content)

@Composable
private fun CapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    contentPadding: PaddingValues,
    solid: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val p = LocalPalette.current
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .liquidPress(press, pressedScale = 1.05f)
            .then(if (solid) Modifier.clip(shape).background(p.accent) else Modifier.glassSurface(p, shape, fallbackTint = if (p.isLight) 0.9f else 0.7f))
            .clip(shape)
            .clickable(interactionSource = press, indication = ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 44.dp)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (solid) p.onAccent else p.textPrimary) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

/**
 * A dialog on a pane of glass, with rounded corners and its buttons at the bottom right, like
 * Apple's alerts. The arguments match Material's AlertDialog; [containerColor] is ignored.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") containerColor: Color = Color.Unspecified,
) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier
                .widthIn(min = 280.dp, max = 420.dp)
                .glassSurface(p, RoundedCornerShape(30.dp), elevation = 24.dp, fallbackTint = if (p.isLight) 0.97f else 0.95f)
                .padding(start = 24.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
        ) {
            if (icon != null) {
                Box(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides p.textPrimary) { icon() }
                }
            }
            if (title != null) {
                Box(Modifier.padding(end = 8.dp, bottom = 10.dp)) {
                    CompositionLocalProvider(LocalContentColor provides p.textPrimary) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                    }
                }
            }
            if (text != null) {
                Box(Modifier.weight(1f, fill = false).padding(end = 8.dp, bottom = 14.dp)) {
                    CompositionLocalProvider(LocalContentColor provides p.textSecondary) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides p.textPrimary) {
                    if (dismissButton != null) { dismissButton(); Spacer(Modifier.width(4.dp)) }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * A sheet that rises from the bottom on a pane of glass, with a grab handle. The arguments match
 * Material's ModalBottomSheet; its own background and handle are replaced.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    @Suppress("UNUSED_PARAMETER") containerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = p.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = if (p.isLight) 0.24f else 0.45f),
        dragHandle = null,
        shape = RoundedCornerShape(30.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .glassSurface(p, RoundedCornerShape(30.dp), elevation = 24.dp, fallbackTint = if (p.isLight) 0.97f else 0.95f),
        ) {
            GrabHandle()
            content()
        }
    }
}

/** The short bar at the top of a sheet that shows it can be dragged. */
@Composable
fun GrabHandle(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.textSecondary.copy(alpha = 0.35f)))
    }
}

/** The back button at the top left of a screen: a small round pane of glass with an arrow. */
@Composable
fun GlassBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val press = remember { MutableInteractionSource() }
    Box(
        modifier
            .padding(end = 12.dp)
            .size(42.dp)
            .liquidPress(press, pressedScale = 1.12f)
            .glassSurface(p, androidx.compose.foundation.shape.CircleShape, fallbackTint = if (p.isLight) 0.9f else 0.7f)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(interactionSource = press, indication = ripple(), role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(
            com.parallax.player.ui.theme.AppIcons.ArrowBack,
            androidx.compose.ui.res.stringResource(com.parallax.player.R.string.cd_back),
            tint = p.textPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}
