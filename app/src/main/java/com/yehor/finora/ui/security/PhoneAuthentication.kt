package com.yehor.finora.ui.security

import android.app.Activity
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Asks who is holding the phone with Android's own prompt: the fingerprint or face set up in the phone, or its PIN,
 * pattern or password. The app only learns whether the check passed.
 */
class PhoneAuthentication(private val activity: Activity?) {

    /** [onPassed] runs once, only after a passed check; a cancelled one does nothing. */
    fun ask(title: String, onPassed: () -> Unit) {
        val activity = activity ?: return
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            // A face that was recognized is enough, without another tap.
            .setConfirmationRequired(false)
            .build()
            .authenticate(
                CancellationSignal(),
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onPassed()
                },
            )
    }
}

@Composable
fun rememberPhoneAuthentication(): PhoneAuthentication {
    val activity = LocalActivity.current
    return remember(activity) { PhoneAuthentication(activity) }
}
