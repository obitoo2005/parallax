package com.parallax.core.vault

import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Thrown when vault data is damaged, truncated, or the key is wrong. */
class VaultCorruptException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * The vault file format: authenticated encryption in fixed-size segments so a video can be read
 * from any position without decrypting everything before it.
 *
 * Layout: header (magic "PXV1", version, segment size, 8-byte nonce prefix), then segments. Each
 * segment is AES-256-GCM with a 12-byte nonce (prefix + segment index) and, as associated data,
 * the header, the segment index and a last-segment flag. Reordering, swapping, truncating or
 * changing any byte makes decryption fail instead of returning wrong data.
 */
object VaultFormat {
    private val MAGIC = byteArrayOf('P'.code.toByte(), 'X'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
    const val VERSION: Byte = 1
    const val HEADER_SIZE = 4 + 1 + 4 + 8
    const val TAG_SIZE = 16
    const val DEFAULT_SEGMENT = 64 * 1024
    private const val MIN_SEGMENT = 4 * 1024
    private const val MAX_SEGMENT = 16 * 1024 * 1024

    class Header(val segmentSize: Int, val noncePrefix: ByteArray, val bytes: ByteArray)

    fun newHeader(segmentSize: Int, random: SecureRandom): Header {
        require(segmentSize in MIN_SEGMENT..MAX_SEGMENT)
        val prefix = ByteArray(8).also(random::nextBytes)
        val bytes = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).put(VERSION).putInt(segmentSize).put(prefix).array()
        return Header(segmentSize, prefix, bytes)
    }

    fun parseHeader(bytes: ByteArray): Header {
        if (bytes.size < HEADER_SIZE) throw VaultCorruptException("Header too short")
        val b = ByteBuffer.wrap(bytes, 0, HEADER_SIZE)
        val magic = ByteArray(4).also { b.get(it) }
        if (!magic.contentEquals(MAGIC)) throw VaultCorruptException("Not a vault file")
        if (b.get() != VERSION) throw VaultCorruptException("Unknown vault version")
        val seg = b.int
        if (seg !in MIN_SEGMENT..MAX_SEGMENT) throw VaultCorruptException("Bad segment size")
        val prefix = ByteArray(8).also { b.get(it) }
        return Header(seg, prefix, bytes.copyOf(HEADER_SIZE))
    }

    fun cipherSize(plainSize: Long, segmentSize: Int): Long {
        val full = plainSize / segmentSize
        val rem = plainSize % segmentSize
        val segments = if (plainSize == 0L) 1 else full + if (rem > 0) 1 else 0
        return HEADER_SIZE + plainSize + segments * TAG_SIZE
    }

    /** The plaintext length for a file of [cipherSize] bytes, or an exception if it can't be valid. */
    fun plainSize(cipherSize: Long, segmentSize: Int): Long {
        val body = cipherSize - HEADER_SIZE
        if (body < TAG_SIZE) throw VaultCorruptException("File too short")
        val unit = segmentSize.toLong() + TAG_SIZE
        val full = body / unit
        val rem = body % unit
        return when {
            rem == 0L -> full * segmentSize
            rem < TAG_SIZE -> throw VaultCorruptException("Truncated segment")
            else -> full * segmentSize + (rem - TAG_SIZE)
        }
    }

    internal fun nonce(prefix: ByteArray, index: Long): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(index.toInt()).array()

    internal fun aad(header: ByteArray, index: Long, last: Boolean): ByteArray =
        ByteBuffer.allocate(header.size + 5).put(header).putInt(index.toInt()).put(if (last) 1 else 0).array()

    internal fun gcm(mode: Int, key: SecretKey, nonce: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_SIZE * 8, nonce))
            updateAAD(aad)
        }
}

/**
 * Encrypts everything written to it into [out] in the vault format. The final segment is only
 * known at [close], so one full segment is held back until more data arrives.
 */
class VaultEncryptingStream(
    private val out: OutputStream,
    private val key: SecretKey,
    segmentSize: Int = VaultFormat.DEFAULT_SEGMENT,
    random: SecureRandom = SecureRandom(),
) : OutputStream() {
    private val header = VaultFormat.newHeader(segmentSize, random)
    private val buffer = ByteArray(segmentSize)
    private var filled = 0
    private var index = 0L
    private var closed = false

    init { out.write(header.bytes) }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        check(!closed) { "closed" }
        var o = off
        var left = len
        while (left > 0) {
            if (filled == buffer.size) flushSegment(last = false)
            val n = minOf(left, buffer.size - filled)
            System.arraycopy(b, o, buffer, filled, n)
            filled += n; o += n; left -= n
        }
    }

    private fun flushSegment(last: Boolean) {
        if (index > 0xFFFF_FFFFL) throw IOException("File too large for the vault")
        val c = VaultFormat.gcm(Cipher.ENCRYPT_MODE, key, VaultFormat.nonce(header.noncePrefix, index), VaultFormat.aad(header.bytes, index, last))
        out.write(c.doFinal(buffer, 0, filled))
        index++
        filled = 0
    }

    override fun flush() = out.flush()

    override fun close() {
        if (closed) return
        closed = true
        try { flushSegment(last = true); out.flush() } finally { out.close() }
    }
}

/** Random-access source of the encrypted bytes, such as a file. */
interface RandomSource {
    val size: Long
    fun readFully(position: Long, buffer: ByteArray, offset: Int, length: Int)
}

/** Reads plaintext at any position from a vault file, decrypting one segment at a time. */
class VaultReader(private val source: RandomSource, private val key: SecretKey) {
    private val header: VaultFormat.Header
    val plainSize: Long
    private val segment: Int
    private val lastIndex: Long
    private var cachedIndex = -1L
    private var cached = ByteArray(0)

    init {
        val h = ByteArray(VaultFormat.HEADER_SIZE)
        if (source.size < VaultFormat.HEADER_SIZE) throw VaultCorruptException("File too short")
        source.readFully(0, h, 0, h.size)
        header = VaultFormat.parseHeader(h)
        segment = header.segmentSize
        plainSize = VaultFormat.plainSize(source.size, segment)
        lastIndex = if (plainSize == 0L) 0 else (plainSize - 1) / segment
        // Decrypting the last segment proves the file isn't truncated and the key is right.
        load(lastIndex)
    }

    private fun load(index: Long) {
        if (index == cachedIndex) return
        val start = index * segment
        val plainLen = minOf(segment.toLong(), plainSize - start).toInt()
        val enc = ByteArray(plainLen + VaultFormat.TAG_SIZE)
        source.readFully(VaultFormat.HEADER_SIZE + index * (segment + VaultFormat.TAG_SIZE), enc, 0, enc.size)
        cached = try {
            VaultFormat.gcm(Cipher.DECRYPT_MODE, key, VaultFormat.nonce(header.noncePrefix, index), VaultFormat.aad(header.bytes, index, index == lastIndex))
                .doFinal(enc)
        } catch (e: GeneralSecurityException) {
            throw VaultCorruptException("Vault data failed its integrity check", e)
        }
        cachedIndex = index
    }

    /** Reads up to [length] bytes at [position]; returns -1 at the end. */
    fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (position >= plainSize) return -1
        var pos = position
        var off = offset
        var left = minOf(length.toLong(), plainSize - position).toInt()
        var total = 0
        while (left > 0) {
            val idx = pos / segment
            load(idx)
            val within = (pos - idx * segment).toInt()
            val n = minOf(left, cached.size - within)
            System.arraycopy(cached, within, buffer, off, n)
            pos += n; off += n; left -= n; total += n
        }
        return total
    }

    fun readAll(): ByteArray {
        require(plainSize <= Int.MAX_VALUE) { "Too large to read into memory" }
        val out = ByteArray(plainSize.toInt())
        var p = 0
        while (p < out.size) p += read(p.toLong(), out, p, out.size - p)
        return out
    }
}

/** Key derivation and small authenticated blobs (for wrapping keys and settings). */
object VaultKeys {
    const val KEY_BYTES = 32

    fun randomKey(random: SecureRandom = SecureRandom()): SecretKey =
        SecretKeySpec(ByteArray(KEY_BYTES).also(random::nextBytes), "AES")

    fun fromBytes(bytes: ByteArray): SecretKey = SecretKeySpec(bytes, "AES")

    /** PBKDF2-HMAC-SHA256 from a PIN or password. */
    fun derive(secret: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_BYTES * 8)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** AES-GCM seal: returns nonce followed by ciphertext and tag. */
    fun seal(key: SecretKey, plain: ByteArray, aad: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        val nonce = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
            updateAAD(aad)
        }
        return nonce + c.doFinal(plain)
    }

    /** Opens a [seal]ed blob; throws [VaultCorruptException] if the key or data is wrong. */
    fun open(key: SecretKey, sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < 12 + 16) throw VaultCorruptException("Blob too short")
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
                updateAAD(aad)
            }.doFinal(sealed, 12, sealed.size - 12)
        } catch (e: GeneralSecurityException) {
            throw VaultCorruptException("Wrong key or damaged data", e)
        }
    }
}
