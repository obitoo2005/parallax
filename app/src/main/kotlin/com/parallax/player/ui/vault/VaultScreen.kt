package com.parallax.player.ui.vault

import android.view.WindowManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parallax.core.format.Formatters
import com.parallax.player.R
import com.parallax.player.ui.components.LoadingState
import com.parallax.player.ui.space.Toggle
import com.parallax.player.ui.theme.LocalPalette
import com.parallax.player.vault.SecretKind
import com.parallax.player.vault.VaultItem
import com.parallax.player.vault.VaultStatus
import kotlinx.coroutines.delay

/** Blocks screenshots, screen recording and the recent-apps preview while shown. */
@Composable
fun SecureWindow(enabled: Boolean) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(enabled, activity) {
        if (enabled) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (enabled) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/** Shows the system biometric sheet whenever the view model asks for one. */
@Composable
private fun BiometricSheet(vm: VaultViewModel) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val request by vm.biometricRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val title = stringResource(R.string.vault_title)
    val unlockSub = stringResource(R.string.vault_bio_prompt_unlock)
    val enableSub = stringResource(R.string.vault_bio_prompt_enable)
    val cancel = stringResource(R.string.vault_bio_use_secret)
    DisposableEffect(request) {
        val r = request
        val signal = r?.let {
            showBiometricPrompt(context, title, if (it.unlock) unlockSub else enableSub, cancel, it.cipher) { outcome ->
                vm.onBiometricOutcome(it, outcome)
            }
        }
        onDispose { signal?.cancel() }
    }
}

@Composable
fun VaultScreen(
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    importUri: android.net.Uri? = null,
    viewModel: VaultViewModel = hiltViewModel(),
) {
    val p = LocalPalette.current
    val status by viewModel.status.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    SecureWindow(prefs.blockScreenshots || status !is VaultStatus.Unlocked)
    BiometricSheet(viewModel)
    LifecycleResumeEffect(Unit) {
        viewModel.capturePosition()
        onPauseOrDispose { }
    }

    // A video sent here from its actions sheet goes in once the vault is open.
    var importDone by androidx.compose.runtime.saveable.rememberSaveable(importUri) { mutableStateOf(importUri == null) }
    LaunchedEffect(status is VaultStatus.Unlocked, importDone) {
        if (!importDone && status is VaultStatus.Unlocked && importUri != null) {
            importDone = true
            viewModel.import(listOf(importUri))
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back), tint = p.textPrimary) }
            Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.titleLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
            if (status is VaultStatus.Unlocked) {
                IconButton(onClick = viewModel::lock) { Icon(Icons.Rounded.Lock, stringResource(R.string.vault_lock_now), tint = p.textPrimary) }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!importDone) {
            Text(
                stringResource(R.string.vault_import_pending), style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        message?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, color = p.accent,
                modifier = Modifier.fillMaxWidth().clickable(onClick = viewModel::clearMessage).padding(16.dp, 6.dp),
            )
        }
        when (val s = status) {
            VaultStatus.NotSetUp -> SetUpView(busy, viewModel)
            is VaultStatus.Locked -> LockedView(s, busy, viewModel)
            VaultStatus.Unlocked -> UnlockedView(viewModel, onOpenPlayer)
        }
    }
}

@Composable
private fun SecretField(value: String, onChange: (String) -> Unit, kind: SecretKind, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(if (kind == SecretKind.PIN) v.filter(Char::isDigit).take(16) else v.take(128)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = if (kind == SecretKind.PIN) KeyboardType.NumberPassword else KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun SecretKind.minLength() = if (this == SecretKind.PIN) 6 else 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetUpView(busy: Boolean, vm: VaultViewModel) {
    val p = LocalPalette.current
    var kind by remember { mutableStateOf(SecretKind.PIN) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var understood by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.vault_intro), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
        Text(stringResource(R.string.vault_intro_encrypt), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        Text(stringResource(R.string.vault_intro_loss), style = MaterialTheme.typography.bodySmall, color = p.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecretKind.entries.forEach { k ->
                FilterChip(selected = kind == k, onClick = { kind = k; first = ""; second = "" }, label = {
                    Text(stringResource(if (k == SecretKind.PIN) R.string.vault_kind_pin else R.string.vault_kind_password))
                })
            }
        }
        Text(
            stringResource(if (kind == SecretKind.PIN) R.string.vault_pin_rule else R.string.vault_password_rule),
            style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
        )
        SecretField(first, { first = it }, kind, stringResource(R.string.vault_new_secret))
        SecretField(second, { second = it }, kind, stringResource(R.string.vault_repeat_secret))
        if (second.isNotEmpty() && first != second) {
            Text(stringResource(R.string.vault_mismatch), style = MaterialTheme.typography.bodySmall, color = p.danger)
        }
        Toggle(stringResource(R.string.vault_understand), understood) { understood = it }
        Button(
            onClick = { vm.setUp(first.toCharArray(), kind); first = ""; second = "" },
            enabled = !busy && understood && first.length >= kind.minLength() && first == second,
        ) { Text(stringResource(R.string.vault_create)) }
    }
}

@Composable
private fun LockedView(s: VaultStatus.Locked, busy: Boolean, vm: VaultViewModel) {
    val p = LocalPalette.current
    var secret by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.waitUntilMs) {
        while (System.currentTimeMillis() < s.waitUntilMs) { now = System.currentTimeMillis(); delay(1_000) }
        now = System.currentTimeMillis()
    }
    val waitSec = ((s.waitUntilMs - now) / 1000).coerceAtLeast(0)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.vault_locked_body), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
        SecretField(
            secret, { secret = it }, s.kind,
            stringResource(if (s.kind == SecretKind.PIN) R.string.vault_enter_pin else R.string.vault_enter_password),
        )
        if (waitSec > 0) {
            Text(stringResource(R.string.vault_wait, waitSec), style = MaterialTheme.typography.bodySmall, color = p.danger)
        } else if (s.failures > 0) {
            Text(pluralStringResource(R.plurals.vault_failures, s.failures, s.failures), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Button(onClick = { vm.unlock(secret.toCharArray()); secret = "" }, enabled = !busy && waitSec == 0L && secret.isNotEmpty()) {
            Text(stringResource(R.string.vault_unlock))
        }
        if (s.biometric && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            LaunchedEffect(Unit) { vm.requestBiometricUnlock() }
            OutlinedButton(onClick = { vm.requestBiometricUnlock() }, enabled = !busy) {
                Icon(Icons.Rounded.Fingerprint, null)
                Text(stringResource(R.string.vault_bio_unlock), modifier = Modifier.padding(start = 6.dp))
            }
        }
        Text(stringResource(R.string.vault_forgot), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockedView(vm: VaultViewModel, onOpenPlayer: () -> Unit) {
    val p = LocalPalette.current
    val items by vm.items.collectAsStateWithLifecycle()
    val thumbs by vm.thumbs.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val deletable by vm.deletable.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var exportId by remember { mutableStateOf<String?>(null) }
    var removeItem by remember { mutableStateOf<VaultItem?>(null) }
    var changing by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.import(uris)
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/*")) { uri ->
        val id = exportId
        exportId = null
        if (uri != null && id != null) vm.export(id, uri)
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.vault.holdOpenForPicker(); importer.launch(arrayOf("video/*")) }, enabled = progress == null) {
                    Icon(Icons.Rounded.Add, null)
                    Text(stringResource(R.string.vault_add), modifier = Modifier.padding(start = 6.dp))
                }
                if (items.isNotEmpty()) TextButton(onClick = { vm.play(0, onOpenPlayer) }) { Text(stringResource(R.string.vault_play_all)) }
            }
            Text(stringResource(R.string.vault_add_note), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(top = 6.dp))
            progress?.let { pr ->
                Text(stringResource(R.string.vault_importing, pr.index + 1, pr.total), style = MaterialTheme.typography.bodySmall, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
                LinearProgressIndicator(progress = { pr.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
        if (items.isEmpty() && progress == null) {
            item { Text(stringResource(R.string.vault_empty), style = MaterialTheme.typography.bodyMedium, color = p.textSecondary, modifier = Modifier.padding(vertical = 24.dp)) }
        }
        items(items.withIndex().toList(), key = { it.value.id }) { (index, item) ->
            LaunchedEffect(item.id) { vm.loadThumb(item) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface)
                    .clickable { vm.play(index, onOpenPlayer) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(96.dp, 54.dp).clip(RoundedCornerShape(8.dp)).background(p.hairline), contentAlignment = Alignment.Center) {
                    val t = thumbs[item.id]
                    if (t != null) Image(t, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Rounded.VideoFile, null, tint = p.textSecondary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(item.name, style = MaterialTheme.typography.bodyLarge, color = p.textPrimary, maxLines = 2)
                    Text(
                        listOfNotNull(
                            item.durationMs?.let(Formatters::duration),
                            Formatters.bytes(item.sizeBytes),
                            if (item.positionMs > 5_000) stringResource(R.string.vault_resume_at, Formatters.duration(item.positionMs)) else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = p.textSecondary,
                    )
                }
                IconButton(onClick = { exportId = item.id; vm.vault.holdOpenForPicker(); exporter.launch(item.name) }) {
                    Icon(Icons.Rounded.FileDownload, stringResource(R.string.vault_export), tint = p.textPrimary)
                }
                IconButton(onClick = { removeItem = item }) { Icon(Icons.Rounded.Delete, stringResource(R.string.vault_remove), tint = p.textPrimary) }
            }
        }
        item {
            HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 12.dp))
            Text(stringResource(R.string.vault_settings), style = MaterialTheme.typography.titleMedium, color = p.textPrimary)
            Text(stringResource(R.string.vault_timeout), style = MaterialTheme.typography.bodyMedium, color = p.textPrimary, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to R.string.vault_timeout_now, 60 to R.string.vault_timeout_1m, 300 to R.string.vault_timeout_5m, 900 to R.string.vault_timeout_15m).forEach { (sec, label) ->
                    FilterChip(selected = prefs.lockTimeoutSec == sec, onClick = { vm.setTimeout(sec) }, label = { Text(stringResource(label)) })
                }
            }
            Toggle(stringResource(R.string.vault_block_screens), prefs.blockScreenshots, stringResource(R.string.vault_block_screens_body)) { vm.setBlockScreenshots(it) }
            val bioOn by vm.biometric.collectAsStateWithLifecycle()
            val bioAvailable = remember { vm.biometricAvailable() }
            if (bioOn || bioAvailable) {
                Toggle(stringResource(R.string.vault_bio_toggle), bioOn, stringResource(R.string.vault_bio_body)) { on ->
                    if (on) vm.requestBiometricEnable() else vm.disableBiometric()
                }
            } else {
                Text(stringResource(R.string.vault_bio_none), style = MaterialTheme.typography.bodySmall, color = p.textSecondary, modifier = Modifier.padding(vertical = 6.dp))
            }
            TextButton(onClick = { changing = true }) { Text(stringResource(R.string.vault_change_secret)) }
            TextButton(onClick = { resetting = true }) { Text(stringResource(R.string.vault_reset), color = p.danger) }
            Text(stringResource(R.string.vault_facts), style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (deletable.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = vm::keepOriginals,
            title = { Text(stringResource(R.string.vault_delete_originals_title)) },
            text = { Text(pluralStringResource(R.plurals.vault_delete_originals_body, deletable.size, deletable.size)) },
            confirmButton = { TextButton(onClick = vm::deleteOriginals) { Text(stringResource(R.string.vault_delete_originals), color = p.danger) } },
            dismissButton = { TextButton(onClick = vm::keepOriginals) { Text(stringResource(R.string.vault_keep_originals)) } },
        )
    }
    removeItem?.let { item ->
        AlertDialog(
            onDismissRequest = { removeItem = null },
            title = { Text(stringResource(R.string.vault_remove_title)) },
            text = { Text(stringResource(R.string.vault_remove_body, item.name)) },
            confirmButton = { TextButton(onClick = { vm.remove(item.id); removeItem = null }) { Text(stringResource(R.string.vault_remove), color = p.danger) } },
            dismissButton = { TextButton(onClick = { removeItem = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (changing) ChangeSecretDialog(vm) { changing = false }
    if (resetting) {
        var typed by remember { mutableStateOf("") }
        val word = stringResource(R.string.vault_reset_word)
        AlertDialog(
            onDismissRequest = { resetting = false },
            title = { Text(stringResource(R.string.vault_reset_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.vault_reset_body, word))
                    OutlinedTextField(typed, { typed = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = typed.trim().equals(word, ignoreCase = true), onClick = { vm.reset(); resetting = false }) {
                    Text(stringResource(R.string.vault_reset), color = p.danger)
                }
            },
            dismissButton = { TextButton(onClick = { resetting = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChangeSecretDialog(vm: VaultViewModel, onDone: () -> Unit) {
    var kind by remember { mutableStateOf(SecretKind.PIN) }
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    val oldKind = (vm.status.value as? VaultStatus.Locked)?.kind
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.vault_change_secret)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    old, { old = it.take(128) }, singleLine = true, label = { Text(stringResource(R.string.vault_current_secret)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (oldKind == SecretKind.PIN) KeyboardType.NumberPassword else KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecretKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k; new = ""; repeat = "" }, label = {
                            Text(stringResource(if (k == SecretKind.PIN) R.string.vault_kind_pin else R.string.vault_kind_password))
                        })
                    }
                }
                SecretField(new, { new = it }, kind, stringResource(R.string.vault_new_secret))
                SecretField(repeat, { repeat = it }, kind, stringResource(R.string.vault_repeat_secret))
            }
        },
        confirmButton = {
            TextButton(
                enabled = old.isNotEmpty() && new.length >= kind.minLength() && new == repeat,
                onClick = { vm.changeSecret(old.toCharArray(), new.toCharArray(), kind); onDone() },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.action_cancel)) } },
    )
}
