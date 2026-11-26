package com.maxim.jarvis.core.security

import android.content.SharedPreferences
import app.cash.turbine.test
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecurityModuleTest {

    // region CryptoManager Tests

    @Test
    fun `encrypt and decrypt roundtrip preserves binary and utf8 payloads`() {
        val cryptoManager = createTestCryptoManager()
        val original = "MAXIM-secret-key-🤖-12345"

        val cipherText = cryptoManager.encryptString(original)
        val decrypted = cryptoManager.decryptString(cipherText)

        assertNotEquals(original, cipherText)
        assertEquals(original, decrypted)
    }

    @Test
    fun `encrypt generates randomized IV for identical plaintexts`() {
        val cryptoManager = createTestCryptoManager()
        val payload = "identical-payload".toByteArray()

        val first = cryptoManager.encrypt(payload)
        val second = cryptoManager.encrypt(payload)

        assertFalse(first.contentEquals(second))
        assertArrayEquals(payload, cryptoManager.decrypt(first))
        assertArrayEquals(payload, cryptoManager.decrypt(second))
    }

    @Test
    fun `decrypt throws CryptoException for wrong key or corrupted payload`() {
        val cryptoManager = createTestCryptoManager()
        val encrypted = cryptoManager.encryptString("sensitive-data", keyAlias = "alias_one")

        try {
            cryptoManager.decryptString(encrypted, keyAlias = "alias_two")
            fail("Expected CryptoException when decrypting with wrong key alias")
        } catch (_: CryptoException) {
            // Expected
        }

        try {
            cryptoManager.decryptString("not!valid!base64!!!")
            fail("Expected CryptoException for invalid Base64 payload")
        } catch (_: CryptoException) {
            // Expected
        }
    }

    @Test
    fun `hashSecret and verifySecret validate credentials accurately`() {
        val cryptoManager = createTestCryptoManager()
        val salt = cryptoManager.generateSalt()
        val hash = cryptoManager.hashSecret("correct-horse-battery".toCharArray(), salt)

        assertTrue(cryptoManager.verifySecret("correct-horse-battery".toCharArray(), salt, hash))
        assertFalse(cryptoManager.verifySecret("wrong-password".toCharArray(), salt, hash))
    }

    @Test
    fun `sha256 and constantTimeEquals behave deterministically`() {
        val cryptoManager = createTestCryptoManager()
        val digestA = cryptoManager.sha256("maxim".toByteArray())
        val digestB = cryptoManager.sha256("maxim".toByteArray())
        val digestC = cryptoManager.sha256("jarvis".toByteArray())

        assertTrue(cryptoManager.constantTimeEquals(digestA, digestB))
        assertFalse(cryptoManager.constantTimeEquals(digestA, digestC))
    }

    // endregion

    // region SecureStorage Tests

    @Test
    fun `saveApiKey getApiKey hasApiKey deleteApiKey clearAllKeys lifecycle`() = runTest {
        val prefs = createInMemorySharedPreferences()
        val storage = SecureStorage(prefs)

        storage.storedProviderIds.test {
            assertEquals(emptySet<String>(), awaitItem())

            storage.saveApiKey("openai", "  sk-test-openai-123  ")
            assertEquals(setOf("openai"), awaitItem())
            assertTrue(storage.hasApiKey("openai"))
            assertEquals("sk-test-openai-123", storage.getApiKey("openai"))

            storage.saveApiKey("anthropic", "sk-ant-456")
            assertEquals(setOf("openai", "anthropic"), awaitItem())

            storage.deleteApiKey("openai")
            assertEquals(setOf("anthropic"), awaitItem())
            assertFalse(storage.hasApiKey("openai"))
            assertNull(storage.getApiKey("openai"))

            storage.saveApiKey("anthropic", "   ")
            assertEquals(emptySet<String>(), awaitItem())
            assertFalse(storage.hasApiKey("anthropic"))

            storage.saveApiKey("gemini", "AIza-test")
            assertEquals(setOf("gemini"), awaitItem())

            storage.clearAllKeys()
            assertEquals(emptySet<String>(), awaitItem())
            assertTrue(storage.getStoredProviderIds().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    // endregion

    // region AppLockManager Tests

    @Test
    fun `pin lock setup validation and lockout counter`() {
        val prefs = createInMemorySharedPreferences()
        val biometricHelper = mockBiometricHelper(canAuth = false)
        var nowMs = 10_000L
        val manager = AppLockManager(
            sharedPreferences = prefs,
            cryptoManager = createTestCryptoManager(),
            biometricHelper = biometricHelper,
            clock = { nowMs },
        )

        assertFalse(manager.isLockEnabled())
        assertFalse(manager.shouldLockOnResume())

        manager.setPin("2580")
        assertTrue(manager.isLockEnabled())
        assertTrue(manager.hasPinLock())
        assertFalse(manager.hasPasswordLock())
        assertFalse(manager.shouldLockOnResume())

        assertFalse(manager.validatePin("0000"))
        assertEquals(1, manager.failedAttempts.value)

        assertTrue(manager.validatePin("2580"))
        assertEquals(0, manager.failedAttempts.value)
    }

    @Test
    fun `password lock replaces pin and biometric toggle works independently`() {
        val prefs = createInMemorySharedPreferences()
        val biometricHelper = mockBiometricHelper(canAuth = true)
        val manager = AppLockManager(
            sharedPreferences = prefs,
            cryptoManager = createTestCryptoManager(),
            biometricHelper = biometricHelper,
            clock = { 1_000L },
        )

        manager.setPin("1234")
        manager.setPasswordLock("AlphaBeta99")

        assertFalse(manager.hasPinLock())
        assertTrue(manager.hasPasswordLock())
        assertTrue(manager.validatePassword("AlphaBeta99"))
        assertFalse(manager.validatePassword("wrong"))

        manager.setBiometricLock(true)
        assertTrue(manager.isBiometricLockEnabled())
        assertTrue(manager.canUnlockWithBiometrics())

        manager.clearAllLocks()
        assertFalse(manager.isLockEnabled())
        assertFalse(manager.hasPasswordLock())
        assertFalse(manager.isBiometricLockEnabled())
    }

    @Test
    fun `shouldLockOnResume respects background timeout and immediate lock`() {
        val prefs = createInMemorySharedPreferences()
        val biometricHelper = mockBiometricHelper(canAuth = false)
        var nowMs = 5_000L
        val manager = AppLockManager(
            sharedPreferences = prefs,
            cryptoManager = createTestCryptoManager(),
            biometricHelper = biometricHelper,
            clock = { nowMs },
        )

        manager.setPin("4321")
        manager.setLockTimeoutMs(30_000L)

        // Foreground active right after setting PIN -> should not lock
        assertFalse(manager.shouldLockOnResume())

        // Backgrounded briefly (10s < 30s) -> stays unlocked
        manager.onAppBackgrounded()
        nowMs += 10_000L
        assertFalse(manager.shouldLockOnResume())

        // Backgrounded beyond timeout (35s >= 30s) -> locks on resume
        manager.onAppBackgrounded()
        nowMs += 35_000L
        assertTrue(manager.shouldLockOnResume())
        assertTrue(manager.lockState.value.isLocked)

        // Unlock again and force immediate lock
        assertTrue(manager.validatePin("4321"))
        assertFalse(manager.lockState.value.isLocked)
        manager.lockNow()
        assertTrue(manager.shouldLockOnResume())
    }

    @Test
    fun `cold restart with persisted credential locks immediately on resume`() {
        val prefs = createInMemorySharedPreferences()
        val cryptoManager = createTestCryptoManager()
        val biometricHelper = mockBiometricHelper(canAuth = false)

        val initialManager = AppLockManager(
            sharedPreferences = prefs,
            cryptoManager = cryptoManager,
            biometricHelper = biometricHelper,
            clock = { 1_000L },
        )
        initialManager.setPin("9876")

        // Simulate process restart with same persisted prefs
        val restartedManager = AppLockManager(
            sharedPreferences = prefs,
            cryptoManager = cryptoManager,
            biometricHelper = biometricHelper,
            clock = { 2_000L },
        )

        assertTrue(restartedManager.isLockEnabled())
        assertTrue(restartedManager.shouldLockOnResume())
    }

    // endregion

    private fun createTestCryptoManager(): CryptoManager {
        val keyMap = linkedMapOf<String, SecretKey>()
        val lock = Any()
        return CryptoManager(
            secretKeyResolver = { alias ->
                synchronized(lock) {
                    keyMap.getOrPut(alias) {
                        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                    }
                }
            },
            keyExistsChecker = { alias -> synchronized(lock) { keyMap.containsKey(alias) } },
            keyDeleter = { alias -> synchronized(lock) { keyMap.remove(alias) } },
        )
    }

    private fun mockBiometricHelper(canAuth: Boolean): BiometricHelper {
        val helper = mockk<BiometricHelper>()
        every { helper.canAuthenticate() } returns canAuth
        every { helper.canAuthenticate(any()) } returns canAuth
        return helper
    }

    private fun createInMemorySharedPreferences(): SharedPreferences {
        val values = linkedMapOf<String, Any?>()
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)

        every { prefs.all } answers { values.toMap() }
        every { prefs.contains(any()) } answers { values.containsKey(firstArg()) }
        every { prefs.getString(any(), any()) } answers {
            values[firstArg()] as? String ?: secondArg()
        }
        every { prefs.getBoolean(any(), any()) } answers {
            values[firstArg()] as? Boolean ?: secondArg()
        }
        every { prefs.getLong(any(), any()) } answers {
            values[firstArg()] as? Long ?: secondArg()
        }
        every { prefs.getInt(any(), any()) } answers {
            values[firstArg()] as? Int ?: secondArg()
        }
        every { prefs.edit() } returns editor

        every { editor.putString(any(), any()) } answers {
            val key = firstArg<String>()
            val value = secondArg<String?>()
            if (value == null) values.remove(key) else values[key] = value
            editor
        }
        every { editor.putBoolean(any(), any()) } answers {
            values[firstArg()] = secondArg<Boolean>()
            editor
        }
        every { editor.putLong(any(), any()) } answers {
            values[firstArg()] = secondArg<Long>()
            editor
        }
        every { editor.putInt(any(), any()) } answers {
            values[firstArg()] = secondArg<Int>()
            editor
        }
        every { editor.remove(any()) } answers {
            values.remove(firstArg())
            editor
        }
        every { editor.clear() } answers {
            values.clear()
            editor
        }
        every { editor.commit() } returns true
        every { editor.apply() } returns Unit

        return prefs
    }
}
