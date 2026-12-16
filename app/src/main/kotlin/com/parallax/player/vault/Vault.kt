package com.parallax.player.vault

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import com.parallax.core.vault.RandomSource
import com.parallax.core.vault.VaultCorruptException
import com.parallax.core.vault.VaultEncryptingStream
import com.parallax.core.vault.VaultKeys
import com.parallax.core.vault.VaultReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

const val VAULT_SCHEME = "pxvault"

enum class SecretKind { PIN, PASSWORD }

sealed interface VaultStatus {
    data object NotSetUp : VaultStatus
    /** [waitUntilMs] is set after repeated wrong attempts. */
    data class Locked(val kind: SecretKind, val failures: Int, val waitUntilMs: Long, val biometric: Boolean = false) : VaultStatus
    data object Unlocked : VaultStatus
}

@Serializable
data class VaultItem(
    val id: String,
    val name: String,
    val mime: String? = null,
    val sizeBytes: Long = 0,
    val durationMs: Long? = null,
    val addedMs: Long = 0,
    val hasThumbnail: Boolean = false,
    /** Private resume point, kept only inside the encrypted index. */
    val positionMs: Long = 0,
)

/** The result of importing one file. The original is untouched until [Vault.deleteOriginal]. */
sealed interface ImportResult {
    data class Done(val item: VaultItem, val source: Uri, val canDeleteOriginal: Boolean) : ImportResult
    data class Failed(val name: String?, val reason: String) : ImportResult
}

/**
 * Private Space: an encrypted media vault. Files are encrypted with a random master key using
 * AES-256-GCM in segments. The master key is sealed twice: by a key derived from the user's PIN
 * or password (PBKDF2), then by a key held in Android Keystore. Opening the vault needs both the
 * secret and this device. The index (names, sizes, resume points) and thumbnails are encrypted too.
 * No decrypted copy of a video is ever written to storage; playback decrypts in memory.
 */
@Singleton
class Vault @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.filesDir, "vault")
    private val metaFile = File(dir, "meta.json")
    private val indexFile = File(dir, "index.bin")
    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()

    @Volatile private var master: SecretKey? = null
    private var backgroundAtMs: Long = 0

    private val _status = MutableStateFlow<VaultStatus>(VaultStatus.NotSetUp)
    val status: StateFlow<VaultStatus> = _status.asStateFlow()

    private val _items = MutableStateFlow<List<VaultItem>>(emptyList())
    val items: StateFlow<List<VaultItem>> = _items.asStateFlow()

    private val _prefs = MutableStateFlow(VaultPrefs())
    val prefs: StateFlow<VaultPrefs> = _prefs.asStateFlow()

    private val _biometric = MutableStateFlow(false)
    /** True when biometric unlock is turned on. */
    val biometric: StateFlow<Boolean> = _biometric.asStateFlow()

    @Serializable
    data class VaultPrefs(val lockTimeoutSec: Int = 0, val blockScreenshots: Boolean = true)

    @Serializable
    private data class Meta(
        val kind: SecretKind,
        val salt: String,
        val iterations: Int,
        /** Device-key sealed (secret-key sealed (master key)). */
        val wrapped: String,
        val failures: Int = 0,
        val waitUntilMs: Long = 0,
        val prefs: VaultPrefs = VaultPrefs(),
        /** The master key wrapped by [BiometricKey]: IV length, IV, ciphertext. Null when off. */
        val bio: String? = null,
    )

    init {
        // Remove leftovers from an import that was interrupted.
        dir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }
        readMeta()?.let { m ->
            _prefs.value = m.prefs
            _biometric.value = m.bio != null
            _status.value = VaultStatus.Locked(m.kind, m.failures, m.waitUntilMs, m.bio != null)
        }
    }

    private fun readMeta(): Meta? = runCatching { json.decodeFromString<Meta>(metaFile.readText()) }.getOrNull()

    private fun writeMeta(m: Meta) {
        dir.mkdirs()
        atomicWrite(metaFile, json.encodeToString(m).toByteArray())
    }

    private fun atomicWrite(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(target)) { tmp.delete(); throw IOException("Couldn't save ${target.name}") }
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    // region Set up, unlock, lock

    suspend fun setUp(secret: CharArray, kind: SecretKind) = withContext(Dispatchers.Default) {
        mutex.withLock {
            check(readMeta() == null) { "Private Space is already set up" }
            dir.mkdirs()
            val key = VaultKeys.randomKey(random)
            writeMeta(wrapMeta(key.encoded, secret, kind, VaultPrefs()))
            master = key
            _items.value = emptyList()
            saveIndexLocked()
            _status.value = VaultStatus.Unlocked
        }
    }

    private fun wrapMeta(masterBytes: ByteArray, secret: CharArray, kind: SecretKind, prefs: VaultPrefs): Meta {
        val salt = ByteArray(16).also(random::nextBytes)
        val derived = VaultKeys.derive(secret, salt, ITERATIONS)
        val inner = VaultKeys.seal(derived, masterBytes, MASTER_AAD, random)
        return Meta(kind, b64(salt), ITERATIONS, b64(DeviceKey.seal(inner)), prefs = prefs)
    }

    /** Returns true when the secret was right. Wrong attempts add a growing wait. */
    suspend fun unlock(secret: CharArray): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            val m = readMeta() ?: return@withLock false
            if (System.currentTimeMillis() < m.waitUntilMs) return@withLock false
            val key = runCatching {
                val inner = DeviceKey.open(unb64(m.wrapped))
                val derived = VaultKeys.derive(secret, unb64(m.salt), m.iterations)
                VaultKeys.fromBytes(VaultKeys.open(derived, inner, MASTER_AAD))
            }.getOrNull()
            if (key == null) {
                val failures = m.failures + 1
                val wait = if (failures >= FREE_ATTEMPTS) {
                    System.currentTimeMillis() + (30_000L shl (failures - FREE_ATTEMPTS).coerceAtMost(7))
                } else 0L
                writeMeta(m.copy(failures = failures, waitUntilMs = wait))
                _status.value = VaultStatus.Locked(m.kind, failures, wait, m.bio != null)
                return@withLock false
            }
            if (m.failures != 0) writeMeta(m.copy(failures = 0, waitUntilMs = 0))
            master = key
            _items.value = loadIndexLocked()
            _status.value = VaultStatus.Unlocked
            true
        }
    }

    fun lock() {
        val m = readMeta() ?: return
        master = null
        _items.value = emptyList()
        _status.value = VaultStatus.Locked(m.kind, m.failures, m.waitUntilMs, m.bio != null)
    }

    @Volatile private var pickerOpen = false

    /** Keeps the vault open while the system file picker covers the app for an import or export. */
    fun holdOpenForPicker() { pickerOpen = true }

    /** Called when the app leaves the screen. */
    fun onAppBackground() {
        if (pickerOpen) return
        backgroundAtMs = System.currentTimeMillis()
        if (_prefs.value.lockTimeoutSec == 0) lock()
    }

    /** Called when the app returns; locks if it was away longer than the timeout. */
    fun onAppForeground() {
        if (pickerOpen) { pickerOpen = false; return }
        val away = System.currentTimeMillis() - backgroundAtMs
        if (backgroundAtMs != 0L && away >= _prefs.value.lockTimeoutSec * 1000L) lock()
        backgroundAtMs = 0
    }

    suspend fun changeSecret(old: CharArray, new: CharArray, kind: SecretKind): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            val m = readMeta() ?: return@withLock false
            val key = runCatching {
                val inner = DeviceKey.open(unb64(m.wrapped))
                VaultKeys.open(VaultKeys.derive(old, unb64(m.salt), m.iterations), inner, MASTER_AAD)
            }.getOrNull() ?: return@withLock false
            writeMeta(wrapMeta(key, new, kind, m.prefs).copy(bio = m.bio))
            true
        }
    }

    /** Whether this phone has a strong biometric (Class 3) set up. Needs Android 11 or newer. */
    fun biometricAvailable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val bm = context.getSystemService(BiometricManager::class.java) ?: return false
        return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** A cipher for turning biometric unlock on. The caller authenticates it with BiometricPrompt. */
    fun biometricEnableCipher(): Cipher? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || master == null) return null
        return runCatching { BiometricKey.encryptCipher() }.getOrNull()
    }

    /** Wraps the master key with the authenticated [cipher]. */
    suspend fun enableBiometric(cipher: Cipher): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            val key = master ?: return@withLock false
            val m = readMeta() ?: return@withLock false
            val sealed = runCatching { cipher.doFinal(key.encoded) }.getOrNull() ?: return@withLock false
            val iv = cipher.iv
            writeMeta(m.copy(bio = b64(byteArrayOf(iv.size.toByte()) + iv + sealed)))
            _biometric.value = true
            true
        }
    }

    sealed interface BiometricStart {
        data class Ready(val cipher: Cipher) : BiometricStart
        /** A fingerprint or face was added or removed, so biometric unlock was turned off. */
        data object Invalidated : BiometricStart
        data object Unavailable : BiometricStart
    }

    /** A cipher for unlocking. The caller authenticates it with BiometricPrompt. */
    suspend fun biometricUnlockCipher(): BiometricStart = withContext(Dispatchers.Default) {
        val blob = readMeta()?.bio?.let(::unb64) ?: return@withContext BiometricStart.Unavailable
        if (blob.isEmpty()) return@withContext BiometricStart.Unavailable
        val ivLen = blob[0].toInt()
        if (ivLen !in 12..16 || blob.size <= 1 + ivLen) return@withContext BiometricStart.Unavailable
        try {
            BiometricStart.Ready(BiometricKey.decryptCipher(blob.copyOfRange(1, 1 + ivLen)))
        } catch (e: KeyPermanentlyInvalidatedException) {
            disableBiometric()
            BiometricStart.Invalidated
        } catch (e: Exception) {
            BiometricStart.Unavailable
        }
    }

    /** Opens the vault with an authenticated [cipher] from [biometricUnlockCipher]. */
    suspend fun unlockWithBiometric(cipher: Cipher): Boolean = withContext(Dispatchers.Default) {
        mutex.withLock {
            val m = readMeta() ?: return@withLock false
            val blob = m.bio?.let(::unb64) ?: return@withLock false
            val ivLen = blob[0].toInt()
            val key = runCatching {
                VaultKeys.fromBytes(cipher.doFinal(blob, 1 + ivLen, blob.size - 1 - ivLen))
            }.getOrNull() ?: return@withLock false
            if (m.failures != 0) writeMeta(m.copy(failures = 0, waitUntilMs = 0))
            master = key
            _items.value = loadIndexLocked()
            _status.value = VaultStatus.Unlocked
            true
        }
    }

    suspend fun disableBiometric() = withContext(Dispatchers.IO) {
        mutex.withLock {
            readMeta()?.let { writeMeta(it.copy(bio = null)) }
            BiometricKey.delete()
            _biometric.value = false
            (_status.value as? VaultStatus.Locked)?.let { _status.value = it.copy(biometric = false) }
        }
    }

    suspend fun setPrefs(p: VaultPrefs) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val m = readMeta() ?: return@withLock
            writeMeta(m.copy(prefs = p))
            _prefs.value = p
        }
    }

    /** Deletes every vault file and the device key. The videos can't be recovered afterwards. */
    suspend fun reset() = withContext(Dispatchers.IO) {
        mutex.withLock {
            master = null
            dir.listFiles()?.forEach { it.delete() }
            DeviceKey.delete()
            BiometricKey.delete()
            _biometric.value = false
            _items.value = emptyList()
            _prefs.value = VaultPrefs()
            _status.value = VaultStatus.NotSetUp
        }
    }

    // endregion

    // region Index

    private fun requireKey(): SecretKey = master ?: throw IOException("Private Space is locked")

    private fun loadIndexLocked(): List<VaultItem> {
        if (!indexFile.exists()) return emptyList()
        val plain = VaultKeys.open(requireKey(), indexFile.readBytes(), INDEX_AAD)
        return json.decodeFromString<List<VaultItem>>(plain.decodeToString())
    }

    private fun saveIndexLocked() {
        val bytes = json.encodeToString(_items.value).toByteArray()
        atomicWrite(indexFile, VaultKeys.seal(requireKey(), bytes, INDEX_AAD, random))
    }

    suspend fun rememberPosition(id: String, positionMs: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (master == null) return@withLock
            _items.value = _items.value.map { if (it.id == id) it.copy(positionMs = positionMs) else it }
            saveIndexLocked()
        }
    }

    // endregion

    // region Import, export, remove

    /**
     * Encrypts [source] into the vault, then reads the whole encrypted copy back and checks it
     * matches before reporting success. The original file is never changed here.
     */
    suspend fun import(source: Uri, onProgress: (Float) -> Unit = {}): ImportResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (name, size) = queryNameSize(resolver, source)
        val key = master ?: return@withContext ImportResult.Failed(name, "locked")
        val id = UUID.randomUUID().toString()
        val part = File(dir, "$id.pxv.part")
        val target = File(dir, "$id.pxv")
        try {
            dir.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            val input = resolver.openInputStream(source) ?: return@withContext ImportResult.Failed(name, "unreadable")
            input.use { ins ->
                VaultEncryptingStream(FileOutputStream(part), key, random = random).use { enc ->
                    DigestOutputStream(enc, digest).use { out -> copy(ins, out, size, onProgress) }
                }
            }
            val expected = digest.digest()
            // Verify: decrypt every byte and compare hashes.
            val check = MessageDigest.getInstance("SHA-256")
            RandomAccessFile(part, "r").use { raf ->
                val reader = VaultReader(FileSource(raf), key)
                val buf = ByteArray(256 * 1024)
                var pos = 0L
                while (true) {
                    val n = reader.read(pos, buf, 0, buf.size)
                    if (n < 0) break
                    check.update(buf, 0, n)
                    pos += n
                }
            }
            if (!MessageDigest.isEqual(expected, check.digest())) throw VaultCorruptException("Verification failed")
            if (!part.renameTo(target)) throw IOException("Couldn't finish saving")

            val (duration, thumb) = probe(source)
            if (thumb != null) atomicWrite(File(dir, "$id.thumb"), VaultKeys.seal(key, thumb, thumbAad(id), random))
            val item = VaultItem(
                id = id,
                name = name ?: id,
                mime = resolver.getType(source),
                sizeBytes = size ?: target.length(),
                durationMs = duration,
                addedMs = System.currentTimeMillis(),
                hasThumbnail = thumb != null,
            )
            mutex.withLock {
                _items.value = _items.value + item
                saveIndexLocked()
            }
            ImportResult.Done(item, source, canDeleteOriginal = canDelete(source))
        } catch (e: Exception) {
            part.delete()
            target.delete()
            ImportResult.Failed(name, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun canDelete(uri: Uri): Boolean = runCatching {
        DocumentsContract.isDocumentUri(context, uri) && context.contentResolver.query(
            uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null,
        )?.use { c -> c.moveToFirst() && (c.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0 } == true
    }.getOrDefault(false)

    /** Deletes the original after the user agreed. Returns false if the provider refused. */
    suspend fun deleteOriginal(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
    }

    /** Writes a decrypted copy to a place the user picked. */
    suspend fun export(id: String, destination: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val key = requireKey()
            RandomAccessFile(File(dir, "$id.pxv"), "r").use { raf ->
                val reader = VaultReader(FileSource(raf), key)
                context.contentResolver.openOutputStream(destination, "w")?.use { out ->
                    val buf = ByteArray(256 * 1024)
                    var pos = 0L
                    while (true) {
                        val n = reader.read(pos, buf, 0, buf.size)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        pos += n
                    }
                } ?: error("no stream")
            }
        }.isSuccess
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireKey()
            File(dir, "$id.pxv").delete()
            File(dir, "$id.thumb").delete()
            _items.value = _items.value.filterNot { it.id == id }
            saveIndexLocked()
        }
    }

    suspend fun thumbnail(id: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { VaultKeys.open(requireKey(), File(dir, "$id.thumb").readBytes(), thumbAad(id)) }.getOrNull()
    }

    /** Opens a decrypting reader for playback. The caller closes the returned file. */
    fun openForPlayback(id: String): Pair<VaultReader, RandomAccessFile> {
        val key = requireKey()
        require(id.matches(ID_PATTERN)) { "Bad id" }
        val raf = RandomAccessFile(File(dir, "$id.pxv"), "r")
        return try { VaultReader(FileSource(raf), key) to raf } catch (e: Exception) { raf.close(); throw e }
    }

    fun uriFor(id: String): Uri = Uri.Builder().scheme(VAULT_SCHEME).authority(id).build()

    // endregion

    private fun queryNameSize(resolver: ContentResolver, uri: Uri): Pair<String?, Long?> = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (!c.moveToFirst()) null to null
            else c.getString(0) to (if (c.isNull(1)) null else c.getLong(1))
        } ?: (null to null)
    }.getOrDefault(null to null)

    private fun copy(input: InputStream, out: OutputStream, total: Long?, onProgress: (Float) -> Unit) {
        val buf = ByteArray(256 * 1024)
        var done = 0L
        var lastReport = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            done += n
            if (total != null && total > 0 && done - lastReport > 4 * 1024 * 1024) {
                lastReport = done
                onProgress((done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }

    /** Duration and a small JPEG frame, read from the original before it's stored. */
    private fun probe(uri: Uri): Pair<Long?, ByteArray?> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val frame = r.getFrameAtTime(((duration ?: 0L) / 10).coerceAtMost(10_000L) * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val thumb = frame?.let { bmp ->
                val w = 320
                val h = (bmp.height * w / bmp.width.coerceAtLeast(1)).coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                ByteArrayOutputStream().use { o ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 80, o)
                    if (scaled !== bmp) scaled.recycle()
                    bmp.recycle()
                    o.toByteArray()
                }
            }
            duration to thumb
        } catch (_: Exception) {
            null to null
        } finally {
            runCatching { r.release() }
        }
    }

    private class FileSource(private val raf: RandomAccessFile) : RandomSource {
        override val size: Long = raf.length()
        override fun readFully(position: Long, buffer: ByteArray, offset: Int, length: Int) {
            synchronized(raf) {
                raf.seek(position)
                raf.readFully(buffer, offset, length)
            }
        }
    }

    companion object {
        private const val ITERATIONS = 310_000
        private const val FREE_ATTEMPTS = 5
        private val MASTER_AAD = "parallax-vault-master-v1".toByteArray()
        private val INDEX_AAD = "parallax-vault-index-v1".toByteArray()
        private fun thumbAad(id: String) = "parallax-vault-thumb-v1:$id".toByteArray()
        private val ID_PATTERN = Regex("[0-9a-f-]{36}")
    }
}
