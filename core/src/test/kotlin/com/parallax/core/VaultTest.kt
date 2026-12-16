package com.parallax.core

import com.parallax.core.vault.RandomSource
import com.parallax.core.vault.VaultCorruptException
import com.parallax.core.vault.VaultEncryptingStream
import com.parallax.core.vault.VaultFormat
import com.parallax.core.vault.VaultKeys
import com.parallax.core.vault.VaultReader
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.SecretKey
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VaultTest {
    private val seg = 4096
    private val key = VaultKeys.randomKey(SecureRandom())

    private fun encrypt(plain: ByteArray, k: SecretKey = key, chunk: Int = 1000): ByteArray {
        val out = ByteArrayOutputStream()
        VaultEncryptingStream(out, k, seg).use { s ->
            var i = 0
            while (i < plain.size) { val n = minOf(chunk, plain.size - i); s.write(plain, i, n); i += n }
        }
        return out.toByteArray()
    }

    private fun source(bytes: ByteArray) = object : RandomSource {
        override val size: Long = bytes.size.toLong()
        override fun readFully(position: Long, buffer: ByteArray, offset: Int, length: Int) {
            System.arraycopy(bytes, position.toInt(), buffer, offset, length)
        }
    }

    @Test
    fun roundTripsAtEverySizeEdge() {
        for (n in listOf(0, 1, seg - 1, seg, seg + 1, 3 * seg, 3 * seg + 5)) {
            val plain = Random(n).nextBytes(n)
            val enc = encrypt(plain)
            assertEquals(VaultFormat.cipherSize(n.toLong(), seg), enc.size.toLong(), "size $n")
            val r = VaultReader(source(enc), key)
            assertEquals(n.toLong(), r.plainSize)
            assertContentEquals(plain, r.readAll(), "content $n")
        }
    }

    @Test
    fun randomAccessReadsMatch() {
        val plain = Random(7).nextBytes(5 * seg + 123)
        val r = VaultReader(source(encrypt(plain)), key)
        val rnd = Random(1)
        repeat(200) {
            val pos = rnd.nextInt(plain.size)
            val len = rnd.nextInt(1, 3 * seg)
            val buf = ByteArray(len)
            val got = r.read(pos.toLong(), buf, 0, len)
            assertEquals(minOf(len, plain.size - pos), got)
            assertContentEquals(plain.copyOfRange(pos, pos + got), buf.copyOf(got))
        }
        assertEquals(-1, r.read(plain.size.toLong(), ByteArray(4), 0, 4))
    }

    @Test
    fun tamperingTruncationAndWrongKeyAreRejected() {
        val plain = Random(3).nextBytes(3 * seg + 10)
        val enc = encrypt(plain)
        val flipped = enc.copyOf().also { it[VaultFormat.HEADER_SIZE + 5] = (it[VaultFormat.HEADER_SIZE + 5].toInt() xor 1).toByte() }
        assertFailsWith<VaultCorruptException> { VaultReader(source(flipped), key).readAll() }
        // Dropping the final segment leaves whole segments, but the new last one wasn't sealed as last.
        val truncated = enc.copyOf((VaultFormat.HEADER_SIZE + 3 * (seg + VaultFormat.TAG_SIZE)))
        assertFailsWith<VaultCorruptException> { VaultReader(source(truncated), key) }
        assertFailsWith<VaultCorruptException> { VaultReader(source(enc), VaultKeys.randomKey()) }
        assertFailsWith<VaultCorruptException> { VaultReader(source(ByteArray(40)), key) }
    }

    @Test
    fun keyDerivationAndSealing() {
        val salt = ByteArray(16) { it.toByte() }
        val a = VaultKeys.derive("123456".toCharArray(), salt, 1000)
        val b = VaultKeys.derive("123456".toCharArray(), salt, 1000)
        val c = VaultKeys.derive("123457".toCharArray(), salt, 1000)
        assertContentEquals(a.encoded, b.encoded)
        val sealed = VaultKeys.seal(a, byteArrayOf(1, 2, 3), "master".toByteArray())
        assertContentEquals(byteArrayOf(1, 2, 3), VaultKeys.open(b, sealed, "master".toByteArray()))
        assertFailsWith<VaultCorruptException> { VaultKeys.open(c, sealed, "master".toByteArray()) }
        assertFailsWith<VaultCorruptException> { VaultKeys.open(a, sealed, "other".toByteArray()) }
    }
}
