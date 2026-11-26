package com.maxim.jarvis.core.security

import android.content.Context
import android.os.Build
import android.os.Looper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Capability status for biometric / device credential authentication on the host device.
 */
enum class BiometricStatus {
    AVAILABLE,
    NO_HARDWARE,
    HARDWARE_UNAVAILABLE,
    NONE_ENROLLED,
    SECURITY_UPDATE_REQUIRED,
    UNSUPPORTED,
    UNKNOWN,
}

/**
 * Wrapper around AndroidX [BiometricManager] and [BiometricPrompt] supporting API 28+ devices
 * with safe handling of API-level authenticator combinations.
 */
@Singleton
class BiometricHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * Returns `true` if biometric authentication is available and enrolled on this device.
     */
    fun canAuthenticate(): Boolean = canAuthenticate(allowDeviceCredential = false)

    /**
     * Returns `true` if authentication is available using biometrics (and optionally device PIN/pattern/password).
     */
    fun canAuthenticate(allowDeviceCredential: Boolean): Boolean =
        getStatus(allowDeviceCredential) == BiometricStatus.AVAILABLE

    /**
     * Returns the detailed [BiometricStatus] for the requested authenticator set.
     */
    fun getStatus(allowDeviceCredential: Boolean = false): BiometricStatus {
        val biometricManager = BiometricManager.from(context)
        val authenticators = resolveAuthenticators(allowDeviceCredential)
        return when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.HARDWARE_UNAVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricStatus.SECURITY_UPDATE_REQUIRED
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricStatus.UNSUPPORTED
            else -> BiometricStatus.UNKNOWN
        }
    }

    /**
     * Prompts the user for biometric verification using default MAXIM copy.
     */
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        authenticate(
            activity = activity,
            title = DEFAULT_TITLE,
            subtitle = DEFAULT_SUBTITLE,
            description = null,
            negativeButtonText = DEFAULT_NEGATIVE_BUTTON,
            allowDeviceCredential = false,
            confirmationRequired = true,
            onFailedAttempt = null,
            onSuccess = onSuccess,
            onError = onError,
        )
    }

    /**
     * Prompts the user for biometric (and optional device credential) verification with custom prompt metadata.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = DEFAULT_TITLE,
        subtitle: String = DEFAULT_SUBTITLE,
        description: String? = null,
        negativeButtonText: String = DEFAULT_NEGATIVE_BUTTON,
        allowDeviceCredential: Boolean = false,
        confirmationRequired: Boolean = true,
        onFailedAttempt: (() -> Unit)? = null,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (!canAuthenticate(allowDeviceCredential)) {
            val message = statusToUserMessage(getStatus(allowDeviceCredential))
            Timber.w("Biometric authentication unavailable: %s", message)
            onError(message)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val message = errString.toString().ifBlank { errorCodeToMessage(errorCode) }
                Timber.d("Biometric authentication ended with code=%d", errorCode)
                onError(message)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onFailedAttempt?.invoke()
            }
        }

        val promptInfo = buildPromptInfo(
            title = title,
            subtitle = subtitle,
            description = description,
            negativeButtonText = negativeButtonText,
            allowDeviceCredential = allowDeviceCredential,
            confirmationRequired = confirmationRequired,
        )

        val showPrompt = {
            if (activity.isFinishing || activity.isDestroyed) {
                onError("Unable to display biometric prompt while activity is closing")
            } else {
                val prompt = BiometricPrompt(activity, executor, callback)
                prompt.authenticate(promptInfo)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            showPrompt()
        } else {
            executor.execute(showPrompt)
        }
    }

    private fun buildPromptInfo(
        title: String,
        subtitle: String,
        description: String?,
        negativeButtonText: String,
        allowDeviceCredential: Boolean,
        confirmationRequired: Boolean,
    ): BiometricPrompt.PromptInfo {
        val authenticators = resolveAuthenticators(allowDeviceCredential)
        return BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .apply {
                if (!description.isNullOrBlank()) {
                    setDescription(description)
                }
                setAllowedAuthenticators(authenticators)
                setConfirmationRequired(confirmationRequired)
                if (!allowDeviceCredential) {
                    setNegativeButtonText(negativeButtonText.ifBlank { DEFAULT_NEGATIVE_BUTTON })
                }
            }
            .build()
    }

    private fun resolveAuthenticators(allowDeviceCredential: Boolean): Int {
        if (!allowDeviceCredential) {
            return BIOMETRIC_STRONG or BIOMETRIC_WEAK
        }
        // API 28-29 do not support combining BIOMETRIC_STRONG with DEVICE_CREDENTIAL.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        }
    }

    private fun statusToUserMessage(status: BiometricStatus): String = when (status) {
        BiometricStatus.AVAILABLE -> "Biometric authentication is available"
        BiometricStatus.NO_HARDWARE -> "This device does not have biometric hardware"
        BiometricStatus.HARDWARE_UNAVAILABLE -> "Biometric sensor is currently unavailable"
        BiometricStatus.NONE_ENROLLED -> "No biometrics enrolled on this device"
        BiometricStatus.SECURITY_UPDATE_REQUIRED -> "A system security update is required for biometrics"
        BiometricStatus.UNSUPPORTED -> "Biometric authentication is not supported on this device"
        BiometricStatus.UNKNOWN -> "Biometric authentication is unavailable"
    }

    private fun errorCodeToMessage(errorCode: Int): String = when (errorCode) {
        BiometricPrompt.ERROR_CANCELED,
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_NEGATIVE_BUTTON -> "Authentication cancelled"
        BiometricPrompt.ERROR_LOCKOUT -> "Too many failed attempts. Try again in 30 seconds"
        BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Biometric authentication is locked. Use your PIN or password"
        BiometricPrompt.ERROR_NO_BIOMETRICS -> "No biometrics enrolled on this device"
        BiometricPrompt.ERROR_HW_NOT_PRESENT -> "Biometric hardware not available"
        BiometricPrompt.ERROR_HW_UNAVAILABLE -> "Biometric sensor is temporarily unavailable"
        else -> "Biometric authentication failed"
    }

    companion object {
        private const val DEFAULT_TITLE = "Unlock MAXIM"
        private const val DEFAULT_SUBTITLE = "Verify your identity to access MAXIM"
        private const val DEFAULT_NEGATIVE_BUTTON = "Cancel"
    }
}
