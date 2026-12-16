package com.parallax.player.ui.vault

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.R
import com.parallax.player.playback.PlayerController
import com.parallax.player.playback.QueueEntry
import com.parallax.player.vault.ImportResult
import com.parallax.player.vault.SecretKind
import com.parallax.player.vault.VAULT_SCHEME
import com.parallax.player.vault.Vault
import com.parallax.player.vault.VaultItem
import com.parallax.player.vault.VaultStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher
import javax.inject.Inject

/** Progress of an import batch: which file of how many, and how far through it. */
data class ImportProgress(val index: Int, val total: Int, val fraction: Float)

@HiltViewModel
class VaultViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val vault: Vault,
    private val controller: PlayerController,
) : ViewModel() {
    val status: StateFlow<VaultStatus> = vault.status
    val items: StateFlow<List<VaultItem>> = vault.items
    val prefs = vault.prefs

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _progress = MutableStateFlow<ImportProgress?>(null)
    val progress: StateFlow<ImportProgress?> = _progress.asStateFlow()

    /** Originals the user may delete now that their encrypted copies were checked. */
    private val _deletable = MutableStateFlow<List<Uri>>(emptyList())
    val deletable: StateFlow<List<Uri>> = _deletable.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _thumbs = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val thumbs: StateFlow<Map<String, ImageBitmap>> = _thumbs.asStateFlow()

    fun clearMessage() { _message.value = null }

    val biometric: StateFlow<Boolean> = vault.biometric

    /** A biometric sheet the screen should show. [unlock] is false when turning biometric unlock on. */
    data class BiometricRequest(val cipher: Cipher, val unlock: Boolean)

    private val _biometricRequest = MutableStateFlow<BiometricRequest?>(null)
    val biometricRequest: StateFlow<BiometricRequest?> = _biometricRequest.asStateFlow()

    fun biometricAvailable() = vault.biometricAvailable()

    fun requestBiometricUnlock() = viewModelScope.launch {
        if (_biometricRequest.value != null) return@launch
        when (val start = vault.biometricUnlockCipher()) {
            is Vault.BiometricStart.Ready -> _biometricRequest.value = BiometricRequest(start.cipher, unlock = true)
            Vault.BiometricStart.Invalidated -> _message.value = context.getString(R.string.vault_bio_invalidated)
            Vault.BiometricStart.Unavailable -> _message.value = context.getString(R.string.vault_bio_unavailable)
        }
    }

    fun requestBiometricEnable() {
        val cipher = vault.biometricEnableCipher()
        if (cipher == null) _message.value = context.getString(R.string.vault_bio_unavailable)
        else _biometricRequest.value = BiometricRequest(cipher, unlock = false)
    }

    fun disableBiometric() = run { vault.disableBiometric() }

    fun onBiometricOutcome(request: BiometricRequest, outcome: BiometricOutcome) {
        _biometricRequest.value = null
        when (outcome) {
            BiometricOutcome.Cancelled -> Unit
            is BiometricOutcome.Error -> _message.value = outcome.message.ifBlank { context.getString(R.string.vault_bio_unavailable) }
            is BiometricOutcome.Success -> run {
                if (request.unlock) {
                    if (!vault.unlockWithBiometric(outcome.cipher)) _message.value = context.getString(R.string.vault_bio_unavailable)
                } else {
                    _message.value = context.getString(if (vault.enableBiometric(outcome.cipher)) R.string.vault_bio_on else R.string.vault_bio_unavailable)
                }
            }
        }
    }

    fun setUp(secret: CharArray, kind: SecretKind) = run {
        vault.setUp(secret, kind)
        secret.fill('\u0000')
    }

    fun unlock(secret: CharArray) = run {
        val ok = vault.unlock(secret)
        secret.fill('\u0000')
        if (!ok) _message.value = context.getString(R.string.vault_wrong_secret)
    }

    fun lock() {
        _thumbs.value = emptyMap()
        vault.lock()
    }

    fun changeSecret(old: CharArray, new: CharArray, kind: SecretKind) = run {
        val ok = vault.changeSecret(old, new, kind)
        old.fill('\u0000'); new.fill('\u0000')
        _message.value = context.getString(if (ok) R.string.vault_secret_changed else R.string.vault_wrong_secret)
    }

    fun reset() = run {
        _thumbs.value = emptyMap()
        vault.reset()
    }

    fun setTimeout(seconds: Int) = viewModelScope.launch { vault.setPrefs(prefs.value.copy(lockTimeoutSec = seconds)) }
    fun setBlockScreenshots(on: Boolean) = viewModelScope.launch { vault.setPrefs(prefs.value.copy(blockScreenshots = on)) }

    fun import(uris: List<Uri>) = run {
        val deletable = ArrayList<Uri>()
        var failed = 0
        uris.forEachIndexed { i, uri ->
            _progress.value = ImportProgress(i, uris.size, 0f)
            when (val r = vault.import(uri) { f -> _progress.update { it?.copy(fraction = f) } }) {
                is ImportResult.Done -> if (r.canDeleteOriginal) deletable += r.source
                is ImportResult.Failed -> failed++
            }
        }
        _progress.value = null
        val added = uris.size - failed
        _message.value = when {
            failed == 0 -> context.resources.getQuantityString(R.plurals.vault_imported, added, added)
            added == 0 -> context.getString(R.string.vault_import_failed)
            else -> context.getString(R.string.vault_import_partial, added, failed)
        }
        _deletable.value = deletable
    }

    fun keepOriginals() { _deletable.value = emptyList() }

    fun deleteOriginals() = run {
        val list = _deletable.value
        _deletable.value = emptyList()
        val deleted = list.count { vault.deleteOriginal(it) }
        _message.value = if (deleted == list.size) context.resources.getQuantityString(R.plurals.vault_originals_deleted, deleted, deleted)
        else context.getString(R.string.vault_originals_some_kept, deleted, list.size - deleted)
    }

    fun export(id: String, destination: Uri) = run {
        _message.value = context.getString(if (vault.export(id, destination)) R.string.vault_exported else R.string.vault_export_failed)
    }

    fun remove(id: String) = run {
        vault.remove(id)
        _thumbs.update { it - id }
    }

    fun loadThumb(item: VaultItem) {
        if (!item.hasThumbnail || _thumbs.value.containsKey(item.id)) return
        viewModelScope.launch {
            val bytes = vault.thumbnail(item.id) ?: return@launch
            val bmp = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return@launch
            _thumbs.update { it + (item.id to bmp) }
        }
    }

    /** Plays the vault from [index]. Titles stay generic outside this screen, such as in the notification. */
    fun play(index: Int, onStarted: () -> Unit) = viewModelScope.launch {
        val list = items.value
        if (list.isEmpty()) return@launch
        val title = context.getString(R.string.vault_private_video)
        controller.play(
            list.map { QueueEntry(vault.uriFor(it.id), title, videoId = null, startMs = it.positionMs.takeIf { p -> p > 5_000 }) },
            index.coerceIn(0, list.lastIndex),
        )
        onStarted()
    }

    /** Keeps the private resume point when the user comes back from the player. */
    fun capturePosition() {
        val s = controller.state.value
        val uri = s.uri ?: return
        if (uri.scheme != VAULT_SCHEME) return
        val id = uri.authority ?: return
        val pos = if (s.isEnded) 0L else controller.positionNow()
        viewModelScope.launch { vault.rememberPosition(id, pos) }
    }

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        _busy.value = true
        try { block() } catch (e: Exception) {
            _message.value = context.getString(R.string.vault_error, e.message ?: e.javaClass.simpleName)
        } finally { _busy.value = false }
    }
}
