package com.maxim.jarvis.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import timber.log.Timber
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cryptographic utilities backed by the Android Keystore for AES-256-GCM symmetric encryption,
 * PBKDF2-HMAC-SHA256 credential hashing, and constant-time digest verification.
 *
 * Ciphertext framing format: `[4-byte big-endian IV length][IV bytes][AES-GCM ciphertext + tag]`.
 */
@Singleton
class CryptoManager internal constructor(
    private val secretKeyResolver: (alias: String) -> SecretKey,
    private val keyExistsChecker: (alias: String) -> Boolean,
    private val keyDeleter: (alias: String) -> Unit,
) {

    @Inject
    constructor() : this(
        secretKeyResolver = ::getOrCreateKeyStoreSecretKey,
        keyExistsChecker = ::hasKeyStoreKey,
        keyDeleter = ::deleteKeyStoreKey,
    )

    private val secureRandom = SecureRandom()

    /**
     * Encrypts [plainText] using AES-256-GCM with the key identified by [keyAlias].
     */
    fun encrypt(
        plainText: ByteArray,
        keyAlias: String = DEFAULT_KEY_ALIAS,
    ): ByteArray {
        require(keyAlias.isNotBlank()) { "keyAlias must not be blank" }
        return try {
            val secretKey = secretKeyResolver(keyAlias)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText)

            ByteBuffer.allocate(INT_BYTE_SIZE + iv.size + cipherText.size)
                .putInt(iv.size)
                .put(iv)
                .put(cipherText)
                .array()
        } catch (e: GeneralSecurityException) {
            Timber.e(e, "AES-GCM encryption failed for alias=%s", keyAlias)
            throw CryptoException("Failed to encrypt payload", e)
        }
    }

    /**
     * Decrypts [encryptedData] previously produced by [encrypt] with [keyAlias].
     */
    fun decrypt(
        encryptedData: ByteArray,
        keyAlias: String = DEFAULT_KEY_ALIAS,
    ): ByteArray {
        require(keyAlias.isNotBlank()) { "keyAlias must not be blank" }
        require(encryptedData.size > INT_BYTE_SIZE) { "Encrypted payload is malformed or empty" }

        return try {
            val buffer = ByteBuffer.wrap(encryptedData)
            val ivLength = buffer.int
            if (ivLength <= 0 || ivLength > MAX_IV_LENGTH_BYTES || buffer.remaining() <= ivLength) {
                throw CryptoException("Invalid IV length in encrypted payload")
            }

            val iv = ByteArray(ivLength)
            buffer.get(iv)
            val cipherText = ByteArray(buffer.remaining())
            buffer.get(cipherText)

            val secretKey = secretKeyResolver(keyAlias)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            cipher.doFinal(cipherText)
        } catch (e: CryptoException) {
            throw e
        } catch (e: GeneralSecurityException) {
            Timber.e(e, "AES-GCM decryption failed for alias=%s", keyAlias)
            throw CryptoException("Failed to decrypt payload", e)
        }
    }

    /**
     * Encrypts UTF-8 [plainText] and returns a Base64-encoded ciphertext payload.
     */
    fun encryptString(
        plainText: String,
        keyAlias: String = DEFAULT_KEY_ALIAS,
    ): String {
        val encrypted = encrypt(plainText.toByteArray(Charsets.UTF_8), keyAlias)
        return Base64.getEncoder().encodeToString(encrypted)
    }

    /**
     * Decrypts a Base64-encoded payload created by [encryptString] back into a UTF-8 string.
     */
    fun decryptString(
        encryptedBase64: String,
        keyAlias: String = DEFAULT_KEY_ALIAS,
    ): String {
        val decoded = try {
            Base64.getDecoder().decode(encryptedBase64)
        } catch (e: IllegalArgumentException) {
            throw CryptoException("Invalid Base64 encrypted payload", e)
        }
        return decrypt(decoded, keyAlias).toString(Charsets.UTF_8)
    }

    /**
     * Returns true if a secret key for [keyAlias] exists.
     */
    fun hasKey(keyAlias: String = DEFAULT_KEY_ALIAS): Boolean {
        if (keyAlias.isBlank()) return false
        return keyExistsChecker(keyAlias)
    }

    /**
     * Deletes the key identified by [keyAlias] from the backing keystore.
     */
    fun deleteKey(keyAlias: String = DEFAULT_KEY_ALIAS) {
        if (keyAlias.isBlank()) return
        keyDeleter(keyAlias)
    }

    /**
     * Generates cryptographically secure random bytes suitable for cryptographic salts.
     */
    fun generateSalt(byteCount: Int = DEFAULT_SALT_BYTES): ByteArray {
        require(byteCount > 0) { "byteCount must be positive" }
        return ByteArray(byteCount).also(secureRandom::nextBytes)
    }

    /**
     * Derives a PBKDF2-HMAC-SHA256 hash from [secret] and [salt], clearing the temporary key spec.
     */
    fun hashSecret(
        secret: CharArray,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS,
        keyLengthBits: Int = PBKDF2_KEY_LENGTH_BITS,
    ): ByteArray {
        require(salt.isNotEmpty()) { "salt must not be empty" }
        require(iterations > 0) { "iterations must be positive" }
        require(keyLengthBits >= 128) { "keyLengthBits must be at least 128" }

        val spec = PBEKeySpec(secret, salt, iterations, keyLengthBits)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } catch (e: GeneralSecurityException) {
            Timber.e(e, "PBKDF2 key derivation failed")
            throw CryptoException("Failed to derive secret hash", e)
        } finally {
            spec.clearPassword()
        }
    }

    /**
     * Verifies [secret] against [expectedHash] and [salt] in constant time.
     */
    fun verifySecret(
        secret: CharArray,
        salt: ByteArray,
        expectedHash: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS,
    ): Boolean {
        if (salt.isEmpty() || expectedHash.isEmpty()) return false
        val derived = hashSecret(
            secret = secret,
            salt = salt,
            iterations = iterations,
            keyLengthBits = expectedHash.size * Byte.SIZE_BITS,
        )
        return constantTimeEquals(derived, expectedHash)
    }

    /**
     * Computes a SHA-256 digest of [input].
     */
    fun sha256(input: ByteArray): ByteArray =
        MessageDigest.getInstance(SHA_256_ALGORITHM).digest(input)

    /**
     * Compares two byte arrays in constant time to mitigate timing side-channel attacks.
     */
    fun constantTimeEquals(first: ByteArray, second: ByteArray): Boolean =
        MessageDigest.isEqual(first, second)

    companion object {
        const val DEFAULT_KEY_ALIAS = "maxim_master_crypto_key"

        private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val SHA_256_ALGORITHM = "SHA-256"

        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val INT_BYTE_SIZE = Int.SIZE_BYTES
        private const val MAX_IV_LENGTH_BYTES = 64

        private const val DEFAULT_SALT_BYTES = 16
        private const val PBKDF2_ITERATIONS = 100_000
        private const val PBKDF2_KEY_LENGTH_BITS = 256

        private val keyLock = Any()

        private fun loadKeyStore(): KeyStore =
            KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }

        private fun hasKeyStoreKey(alias: String): Boolean = try {
            loadKeyStore().containsAlias(alias)
        } catch (e: Exception) {
            Timber.e(e, "Failed to query AndroidKeyStore alias=%s", alias)
            false
        }

        private fun deleteKeyStoreKey(alias: String) {
            synchronized(keyLock) {
                try {
                    val keyStore = loadKeyStore()
                    if (keyStore.containsAlias(alias)) {
                        keyStore.deleteEntry(alias)
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to delete AndroidKeyStore alias=%s", alias)
                }
            }
        }

        private fun getOrCreateKeyStoreSecretKey(alias: String): SecretKey {
            synchronized(keyLock) {
                val keyStore = loadKeyStore()
                val existingEntry = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
                if (existingEntry != null) {
                    return existingEntry.secretKey
                }

                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE_PROVIDER,
                )
                val spec = KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()

                keyGenerator.init(spec)
                return keyGenerator.generateKey()
            }
        }
    }
}

/**
 * Thrown when an encryption, decryption, or key-derivation operation fails.
 */
class CryptoException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
