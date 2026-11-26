package com.maxim.jarvis.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Active primary credential method configured for MAXIM app lock.
 */
enum class AppLockMethod {
    NONE,
    PIN,
    PASSWORD,
    BIOMETRIC_ONLY,
}

/**
 * Snapshot of MAXIM's current app-lock configuration and lock state.
 */
data class AppLockState(
    val isEnabled: Boolean,
    val isLocked: Boolean,
    val activeMethod: AppLockMethod,
    val isBiometricEnabled: Boolean,
    val hasPin: Boolean,
    val hasPassword: Boolean,
    val lockTimeoutMs: Long,
)

/**
 * Manages MAXIM's local app lock using salted PBKDF2-HMAC-SHA256 credential hashes
 * stored in [EncryptedSharedPreferences], optional biometric unlock, and resume-lock timing.
 */
@Singleton
class AppLockManager internal constructor(
    private val sharedPreferences: SharedPreferences,
    private val cryptoManager: CryptoManager,
    private val biometricHelper: BiometricHelper,
    private val clock: () -> Long,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        cryptoManager: CryptoManager,
        biometricHelper: BiometricHelper,
    ) : this(
        sharedPreferences = createEncryptedSharedPreferences(context),
        cryptoManager = cryptoManager,
        biometricHelper = biometricHelper,
        clock = System::currentTimeMillis,
    )

    private val lock = Any()

    @Volatile
    private var hasUnlockedInSession: Boolean = false

    @Volatile
    private var lastBackgroundedAtMs: Long? = null

    private val _failedAttempts = MutableStateFlow(0)
    val failedAttempts: StateFlow<Int> = _failedAttempts.asStateFlow()

    private val _lockState = MutableStateFlow(computeLockState(lockedOverride = isLockEnabledInternal()))
    val lockState: StateFlow<AppLockState> = _lockState.asStateFlow()

    /**
     * Returns `true` if any app lock mechanism (PIN, password, or biometric lock) is enabled.
     */
    fun isLockEnabled(): Boolean = synchronized(lock) {
        isLockEnabledInternal()
    }

    /**
     * Configures a numeric PIN lock with a salted PBKDF2-HMAC-SHA256 hash.
     * Replaces any previously configured password lock as the primary fallback credential.
     */
    fun setPin(pin: String) {
        val trimmed = pin.trim()
        require(trimmed.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH) {
            "PIN must be between $MIN_PIN_LENGTH and $MAX_PIN_LENGTH digits"
        }
        require(trimmed.all { it.isDigit() }) {
            "PIN must contain digits only"
        }

        val salt = cryptoManager.generateSalt()
        val hash = cryptoManager.hashSecret(trimmed.toCharArray(), salt)

        synchronized(lock) {
            sharedPreferences.edit()
                .putString(KEY_PIN_SALT, encodeBase64(salt))
                .putString(KEY_PIN_HASH, encodeBase64(hash))
                .remove(KEY_PASSWORD_SALT)
                .remove(KEY_PASSWORD_HASH)
                .putString(KEY_PRIMARY_METHOD, AppLockMethod.PIN.name)
                .apply()

            hasUnlockedInSession = true
            _failedAttempts.value = 0
            refreshState(isLocked = false)
        }
    }

    /**
     * Validates [pin] against the stored PIN hash in constant time.
     * Marks the session unlocked when valid.
     */
    fun validatePin(pin: String): Boolean {
        if (pin.isBlank()) return false

        val (storedSalt, storedHash) = synchronized(lock) {
            decodeBase64(sharedPreferences.getString(KEY_PIN_SALT, null)) to
                decodeBase64(sharedPreferences.getString(KEY_PIN_HASH, null))
        }
        if (storedSalt == null || storedHash == null) return false

        val isValid = cryptoManager.verifySecret(
            secret = pin.trim().toCharArray(),
            salt = storedSalt,
            expectedHash = storedHash,
        )

        synchronized(lock) {
            if (isValid) {
                _failedAttempts.value = 0
                markUnlockedLocked()
            } else {
                _failedAttempts.value = _failedAttempts.value + 1
            }
        }
        return isValid
    }

    /**
     * Configures an alphanumeric password lock with a salted PBKDF2-HMAC-SHA256 hash.
     * Replaces any previously configured PIN lock as the primary fallback credential.
     */
    fun setPasswordLock(password: String) {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "Password must be at least $MIN_PASSWORD_LENGTH characters"
        }

        val salt = cryptoManager.generateSalt()
        val hash = cryptoManager.hashSecret(password.toCharArray(), salt)

        synchronized(lock) {
            sharedPreferences.edit()
                .putString(KEY_PASSWORD_SALT, encodeBase64(salt))
                .putString(KEY_PASSWORD_HASH, encodeBase64(hash))
                .remove(KEY_PIN_SALT)
                .remove(KEY_PIN_HASH)
                .putString(KEY_PRIMARY_METHOD, AppLockMethod.PASSWORD.name)
                .apply()

            hasUnlockedInSession = true
            _failedAttempts.value = 0
            refreshState(isLocked = false)
        }
    }

    /**
     * Validates [password] against the stored password hash in constant time.
     * Marks the session unlocked when valid.
     */
    fun validatePassword(password: String): Boolean {
        if (password.isEmpty()) return false

        val (storedSalt, storedHash) = synchronized(lock) {
            decodeBase64(sharedPreferences.getString(KEY_PASSWORD_SALT, null)) to
                decodeBase64(sharedPreferences.getString(KEY_PASSWORD_HASH, null))
        }
        if (storedSalt == null || storedHash == null) return false

        val isValid = cryptoManager.verifySecret(
            secret = password.toCharArray(),
            salt = storedSalt,
            expectedHash = storedHash,
        )

        synchronized(lock) {
            if (isValid) {
                _failedAttempts.value = 0
                markUnlockedLocked()
            } else {
                _failedAttempts.value = _failedAttempts.value + 1
            }
        }
        return isValid
    }

    /**
     * Returns `true` if a password lock credential is currently configured.
     */
    fun hasPasswordLock(): Boolean = synchronized(lock) {
        hasPasswordInternal()
    }

    /**
     * Returns `true` if a numeric PIN lock credential is currently configured.
     */
    fun hasPinLock(): Boolean = synchronized(lock) {
        hasPinInternal()
    }

    /**
     * Enables or disables biometric unlock for the app lock screen.
     */
    fun setBiometricLock(enabled: Boolean) {
        synchronized(lock) {
            sharedPreferences.edit()
                .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
                .apply()
            if (!isLockEnabledInternal()) {
                hasUnlockedInSession = false
                refreshState(isLocked = false)
            } else {
                refreshState(isLocked = _lockState.value.isLocked)
            }
        }
    }

    /**
     * Returns `true` if biometric unlock is enabled in settings.
     */
    fun isBiometricLockEnabled(): Boolean = synchronized(lock) {
        sharedPreferences.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    /**
     * Returns `true` when biometric unlock is enabled and hardware biometrics are ready.
     */
    fun canUnlockWithBiometrics(): Boolean =
        isBiometricLockEnabled() && biometricHelper.canAuthenticate()

    /**
     * Evaluates whether the app should present the lock screen upon returning to the foreground.
     */
    fun shouldLockOnResume(): Boolean = synchronized(lock) {
        if (!isLockEnabledInternal()) {
            refreshState(isLocked = false)
            return@synchronized false
        }

        if (!hasUnlockedInSession || _lockState.value.isLocked) {
            refreshState(isLocked = true)
            return@synchronized true
        }

        val backgroundedAt = lastBackgroundedAtMs
        if (backgroundedAt != null) {
            val elapsedMs = (clock() - backgroundedAt).coerceAtLeast(0L)
            val timeoutMs = getLockTimeoutMsInternal()
            lastBackgroundedAtMs = null
            if (elapsedMs >= timeoutMs) {
                refreshState(isLocked = true)
                return@synchronized true
            }
        }

        false
    }

    /**
     * Records the timestamp when the app moves into the background (`onStop` / `ON_STOP`).
     */
    fun onAppBackgrounded() {
        synchronized(lock) {
            if (isLockEnabledInternal()) {
                lastBackgroundedAtMs = clock()
            }
        }
    }

    /**
     * Marks the current session unlocked (for example after successful biometric verification).
     */
    fun markUnlocked() {
        synchronized(lock) {
            _failedAttempts.value = 0
            markUnlockedLocked()
        }
    }

    /**
     * Immediately locks the app session when lock protection is enabled.
     */
    fun lockNow() {
        synchronized(lock) {
            if (isLockEnabledInternal()) {
                hasUnlockedInSession = false
                refreshState(isLocked = true)
            }
        }
    }

    /**
     * Configures how long the app may remain in the background before locking on resume.
     * Defaults to `0L` (lock immediately on every background return).
     */
    fun setLockTimeoutMs(timeoutMs: Long) {
        require(timeoutMs >= 0L) { "timeoutMs must be non-negative" }
        synchronized(lock) {
            sharedPreferences.edit()
                .putLong(KEY_LOCK_TIMEOUT_MS, timeoutMs)
                .apply()
            refreshState(isLocked = _lockState.value.isLocked)
        }
    }

    /**
     * Returns the configured background lock grace period in milliseconds.
     */
    fun getLockTimeoutMs(): Long = synchronized(lock) {
        getLockTimeoutMsInternal()
    }

    /**
     * Removes any configured PIN credential while preserving biometric or password settings if present.
     */
    fun clearPin() {
        synchronized(lock) {
            sharedPreferences.edit()
                .remove(KEY_PIN_SALT)
                .remove(KEY_PIN_HASH)
                .apply()
            refreshState(isLocked = if (isLockEnabledInternal()) _lockState.value.isLocked else false)
        }
    }

    /**
     * Removes any configured password credential while preserving biometric or PIN settings if present.
     */
    fun clearPasswordLock() {
        synchronized(lock) {
            sharedPreferences.edit()
                .remove(KEY_PASSWORD_SALT)
                .remove(KEY_PASSWORD_HASH)
                .apply()
            refreshState(isLocked = if (isLockEnabledInternal()) _lockState.value.isLocked else false)
        }
    }

    /**
     * Disables all app lock mechanisms and clears stored PIN/password hashes.
     */
    fun clearAllLocks() {
        synchronized(lock) {
            sharedPreferences.edit()
                .remove(KEY_PIN_SALT)
                .remove(KEY_PIN_HASH)
                .remove(KEY_PASSWORD_SALT)
                .remove(KEY_PASSWORD_HASH)
                .remove(KEY_BIOMETRIC_ENABLED)
                .remove(KEY_PRIMARY_METHOD)
                .apply()
            hasUnlockedInSession = false
            lastBackgroundedAtMs = null
            _failedAttempts.value = 0
            refreshState(isLocked = false)
        }
    }

    private fun markUnlockedLocked() {
        hasUnlockedInSession = true
        lastBackgroundedAtMs = null
        refreshState(isLocked = false)
    }

    private fun hasPinInternal(): Boolean =
        !sharedPreferences.getString(KEY_PIN_SALT, null).isNullOrBlank() &&
            !sharedPreferences.getString(KEY_PIN_HASH, null).isNullOrBlank()

    private fun hasPasswordInternal(): Boolean =
        !sharedPreferences.getString(KEY_PASSWORD_SALT, null).isNullOrBlank() &&
            !sharedPreferences.getString(KEY_PASSWORD_HASH, null).isNullOrBlank()

    private fun isBiometricEnabledInternal(): Boolean =
        sharedPreferences.getBoolean(KEY_BIOMETRIC_ENABLED, false)

    private fun isLockEnabledInternal(): Boolean =
        hasPinInternal() || hasPasswordInternal() || isBiometricEnabledInternal()

    private fun getLockTimeoutMsInternal(): Long =
        sharedPreferences.getLong(KEY_LOCK_TIMEOUT_MS, DEFAULT_LOCK_TIMEOUT_MS)

    private fun resolveActiveMethod(): AppLockMethod = when {
        hasPinInternal() -> AppLockMethod.PIN
        hasPasswordInternal() -> AppLockMethod.PASSWORD
        isBiometricEnabledInternal() -> AppLockMethod.BIOMETRIC_ONLY
        else -> AppLockMethod.NONE
    }

    private fun computeLockState(lockedOverride: Boolean): AppLockState = AppLockState(
        isEnabled = isLockEnabledInternal(),
        isLocked = lockedOverride && isLockEnabledInternal(),
        activeMethod = resolveActiveMethod(),
        isBiometricEnabled = isBiometricEnabledInternal(),
        hasPin = hasPinInternal(),
        hasPassword = hasPasswordInternal(),
        lockTimeoutMs = getLockTimeoutMsInternal(),
    )

    private fun refreshState(isLocked: Boolean) {
        _lockState.value = computeLockState(lockedOverride = isLocked)
    }

    private fun encodeBase64(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)

    private fun decodeBase64(value: String?): ByteArray? =
        if (value.isNullOrBlank()) null else try {
            Base64.getDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 12
        const val MIN_PASSWORD_LENGTH = 4
        const val DEFAULT_LOCK_TIMEOUT_MS = 0L

        private const val ENCRYPTED_PREFS_FILE = "maxim_app_lock_secure_prefs"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PASSWORD_SALT = "password_salt"
        private const val KEY_PASSWORD_HASH = "password_hash"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_PRIMARY_METHOD = "primary_method"
        private const val KEY_LOCK_TIMEOUT_MS = "lock_timeout_ms"

        private fun createEncryptedSharedPreferences(context: Context): SharedPreferences {
            val appContext = context.applicationContext
            return try {
                buildEncryptedPreferences(appContext)
            } catch (e: GeneralSecurityException) {
                Timber.e(e, "AppLock store failed security validation; resetting store")
                appContext.deleteSharedPreferences(ENCRYPTED_PREFS_FILE)
                buildEncryptedPreferences(appContext)
            } catch (e: IOException) {
                Timber.e(e, "AppLock store I/O error; resetting store")
                appContext.deleteSharedPreferences(ENCRYPTED_PREFS_FILE)
                buildEncryptedPreferences(appContext)
            }
        }

        private fun buildEncryptedPreferences(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            return EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
