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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypted API key storage backed by [EncryptedSharedPreferences] (AES256-SIV keys + AES256-GCM values).
 *
 * Security guarantee: API key values are never written to logs in plaintext or masked form.
 */
@Singleton
class SecureStorage internal constructor(
    private val sharedPreferences: SharedPreferences,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(createEncryptedSharedPreferences(context))

    private val lock = Any()
    private val _storedProviderIds = MutableStateFlow(readStoredProviderIds())

    /**
     * Reactive set of provider identifiers that currently have a stored API key.
     */
    @get:JvmName("getStoredProviderIdsFlow")
    val storedProviderIds: StateFlow<Set<String>> = _storedProviderIds.asStateFlow()

    /**
     * Saves or replaces the [apiKey] associated with [providerId].
     * If [apiKey] is blank, any existing key for [providerId] is removed.
     */
    fun saveApiKey(providerId: String, apiKey: String) {
        val normalizedProviderId = providerId.trim()
        require(normalizedProviderId.isNotEmpty()) { "providerId must not be blank" }

        val normalizedKey = apiKey.trim()
        if (normalizedKey.isEmpty()) {
            deleteApiKey(normalizedProviderId)
            return
        }

        synchronized(lock) {
            sharedPreferences.edit()
                .putString(preferenceKey(normalizedProviderId), normalizedKey)
                .apply()
            _storedProviderIds.value = readStoredProviderIds()
        }
    }

    /**
     * Returns the stored API key for [providerId], or `null` if none is stored.
     */
    fun getApiKey(providerId: String): String? {
        val normalizedProviderId = providerId.trim()
        if (normalizedProviderId.isEmpty()) return null

        return synchronized(lock) {
            sharedPreferences.getString(preferenceKey(normalizedProviderId), null)
                ?.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Deletes the API key stored for [providerId], if present.
     */
    fun deleteApiKey(providerId: String) {
        val normalizedProviderId = providerId.trim()
        if (normalizedProviderId.isEmpty()) return

        synchronized(lock) {
            sharedPreferences.edit()
                .remove(preferenceKey(normalizedProviderId))
                .apply()
            _storedProviderIds.value = readStoredProviderIds()
        }
    }

    /**
     * Returns `true` if a non-blank API key is stored for [providerId].
     */
    fun hasApiKey(providerId: String): Boolean {
        val normalizedProviderId = providerId.trim()
        if (normalizedProviderId.isEmpty()) return false

        return synchronized(lock) {
            !sharedPreferences.getString(preferenceKey(normalizedProviderId), null).isNullOrBlank()
        }
    }

    /**
     * Removes all stored API keys from encrypted storage.
     */
    fun clearAllKeys() {
        synchronized(lock) {
            val editor = sharedPreferences.edit()
            sharedPreferences.all.keys
                .filter { it.startsWith(KEY_PREFIX) }
                .forEach { key -> editor.remove(key) }
            editor.apply()
            _storedProviderIds.value = emptySet()
        }
    }

    /**
     * Returns the set of provider IDs that currently have stored keys.
     */
    fun getStoredProviderIds(): Set<String> = synchronized(lock) {
        readStoredProviderIds()
    }

    private fun readStoredProviderIds(): Set<String> =
        sharedPreferences.all.entries
            .asSequence()
            .filter { (key, value) ->
                key.startsWith(KEY_PREFIX) && (value as? String)?.isNotBlank() == true
            }
            .map { (key, _) -> key.removePrefix(KEY_PREFIX) }
            .toSet()

    private fun preferenceKey(providerId: String): String = "$KEY_PREFIX$providerId"

    companion object {
        private const val ENCRYPTED_PREFS_FILE = "maxim_api_keys_secure_prefs"
        private const val KEY_PREFIX = "api_key_"

        private fun createEncryptedSharedPreferences(context: Context): SharedPreferences {
            val appContext = context.applicationContext
            return try {
                buildEncryptedPreferences(appContext)
            } catch (e: GeneralSecurityException) {
                Timber.e(e, "Encrypted API key store failed security validation; resetting store")
                appContext.deleteSharedPreferences(ENCRYPTED_PREFS_FILE)
                buildEncryptedPreferences(appContext)
            } catch (e: IOException) {
                Timber.e(e, "Encrypted API key store I/O error; resetting store")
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
