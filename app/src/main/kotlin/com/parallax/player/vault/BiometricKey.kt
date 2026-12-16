package com.parallax.player.vault

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A Keystore key that only works right after a strong biometric check (Class 3: fingerprint or
 * secure face). Adding or removing a fingerprint or face makes it permanently unusable, so the
 * PIN or password is needed again. It wraps a second copy of the vault's master key.
 */
internal object BiometricKey {
    private const val ALIAS = "parallax_vault_bio_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Creates a fresh key and returns a cipher to wrap the master key once the user authenticates. */
    @RequiresApi(Build.VERSION_CODES.R)
    fun encryptCipher(): Cipher {
        delete()
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build(),
        )
        return Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, gen.generateKey()) }
    }

    /**
     * Returns a cipher that unwraps the master key after the user authenticates. Throws
     * [android.security.keystore.KeyPermanentlyInvalidatedException] when biometrics changed.
     */
    fun decryptCipher(iv: ByteArray): Cipher {
        val key = keyStore().getKey(ALIAS, null) as? SecretKey ?: throw IllegalStateException("No biometric key")
        return Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
    }

    fun delete() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }
}
