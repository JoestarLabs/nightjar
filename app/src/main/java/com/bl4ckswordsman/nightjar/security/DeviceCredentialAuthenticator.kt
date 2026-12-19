package com.bl4ckswordsman.nightjar.security

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Outcome of a device-credential (PIN, pattern, or password) authentication prompt.
 */
enum class DeviceAuthOutcome {
    AUTHENTICATED,
    CANCELED,
    NO_CREDENTIAL_ENROLLED,
    ERROR,
}

/**
 * Verifies the device lock screen credential (PIN, pattern, or password) without allowing
 * biometric bypass.
 */
interface DeviceCredentialAuthenticator {
    /** Returns true if the device currently has a PIN, pattern, or password configured. */
    fun isDeviceSecure(context: Context): Boolean

    /**
     * Presents the system device-credential prompt attached to the given Activity [context].
     */
    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        cancellationSignal: CancellationSignal,
        onResult: (DeviceAuthOutcome, String?) -> Unit,
    )
}

/**
 * Framework [BiometricPrompt] implementation restricted strictly to
 * [BiometricManager.Authenticators.DEVICE_CREDENTIAL] (zero extra dependencies; requires API 30+).
 */
@Singleton
class AndroidDeviceCredentialAuthenticator @Inject constructor() : DeviceCredentialAuthenticator {

    override fun isDeviceSecure(context: Context): Boolean {
        return context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    }

    override fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        cancellationSignal: CancellationSignal,
        onResult: (DeviceAuthOutcome, String?) -> Unit,
    ) {
        if (!isDeviceSecure(context)) {
            onResult(DeviceAuthOutcome.NO_CREDENTIAL_ENROLLED, null)
            return
        }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onResult(DeviceAuthOutcome.AUTHENTICATED, null)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                when (errorCode) {
                    BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                    BiometricPrompt.BIOMETRIC_ERROR_CANCELED ->
                        onResult(DeviceAuthOutcome.CANCELED, null)

                    BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL ->
                        onResult(DeviceAuthOutcome.NO_CREDENTIAL_ENROLLED, null)

                    else ->
                        onResult(DeviceAuthOutcome.ERROR, errString?.toString())
                }
            }

            override fun onAuthenticationFailed() {
                // Keep system prompt open so the user can retry.
            }
        }

        try {
            // Never call setNegativeButton when DEVICE_CREDENTIAL is allowed (throws IllegalArgumentException).
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(cancellationSignal, ContextCompat.getMainExecutor(context), callback)
        } catch (e: Exception) {
            onResult(DeviceAuthOutcome.ERROR, e.localizedMessage ?: e.message)
        }
    }
}
