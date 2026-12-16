package com.parallax.player.ui.vault

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import javax.crypto.Cipher

/** What came back from the system biometric sheet. */
sealed interface BiometricOutcome {
    data class Success(val cipher: Cipher) : BiometricOutcome
    data class Error(val message: String) : BiometricOutcome
    data object Cancelled : BiometricOutcome
}

/**
 * Shows Android's own biometric sheet bound to [cipher], so the Keystore key works only after a
 * strong fingerprint or face check. Returns a signal that cancels the sheet.
 */
@RequiresApi(Build.VERSION_CODES.R)
fun showBiometricPrompt(
    context: Context,
    title: String,
    subtitle: String,
    cancelLabel: String,
    cipher: Cipher,
    onOutcome: (BiometricOutcome) -> Unit,
): CancellationSignal {
    val executor = context.mainExecutor
    val prompt = BiometricPrompt.Builder(context)
        .setTitle(title)
        .setSubtitle(subtitle)
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .setNegativeButton(cancelLabel, executor) { _, _ -> onOutcome(BiometricOutcome.Cancelled) }
        .setConfirmationRequired(false)
        .build()
    val signal = CancellationSignal()
    prompt.authenticate(
        BiometricPrompt.CryptoObject(cipher), signal, executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val c = result.cryptoObject?.cipher
                onOutcome(if (c != null) BiometricOutcome.Success(c) else BiometricOutcome.Error(""))
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onOutcome(
                    if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                        BiometricOutcome.Cancelled
                    } else BiometricOutcome.Error(errString.toString()),
                )
            }
            // onAuthenticationFailed: a single attempt didn't match; the sheet stays open.
        },
    )
    return signal
}
