package com.parallax.player.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.parallax.core.vault.VaultCorruptException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * An AES key held by Android Keystore. It never leaves the device's secure hardware or keystore,
 * so the vault's key file is useless when copied to another device.
 */
internal object DeviceKey {
    private const val ALIAS = "parallax_vault_device_key"

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(create: Boolean): SecretKey? {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    /** Returns the IV followed by the ciphertext. */
    fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(create = true))
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    fun open(sealed: ByteArray): ByteArray {
        val k = key(create = false) ?: throw VaultCorruptException("The device key for Private Space is missing")
        if (sealed.isEmpty()) throw VaultCorruptException("Empty key blob")
        val ivLen = sealed[0].toInt()
        if (ivLen !in 12..16 || sealed.size < 1 + ivLen + 16) throw VaultCorruptException("Bad key blob")
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, sealed, 1, ivLen))
                doFinal(sealed, 1 + ivLen, sealed.size - 1 - ivLen)
            }
        } catch (e: GeneralSecurityException) {
            throw VaultCorruptException("The device key couldn't open Private Space", e)
        }
    }

    fun delete() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }
}
