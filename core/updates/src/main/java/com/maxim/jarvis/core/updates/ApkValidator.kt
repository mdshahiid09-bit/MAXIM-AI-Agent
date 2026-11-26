package com.maxim.jarvis.core.updates

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.security.CryptoManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Result of validating a downloaded APK before launching the Android package installer.
 */
sealed interface ApkValidationResult {
    data class Valid(
        val packageName: String,
        val versionName: String,
        val sha256Hex: String,
    ) : ApkValidationResult

    data class Invalid(val reason: String) : ApkValidationResult
}

/**
 * Validates downloaded update APKs by checking file existence, optional SHA-256 checksum,
 * expected MAXIM package name (`com.maxim.jarvis` / `com.maxim.jarvis.debug`), and
 * signing certificate match against the currently installed application.
 */
@Singleton
class ApkValidator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun validate(
        apkFile: File,
        expectedSha256: String? = null,
    ): ApkValidationResult = withContext(ioDispatcher) {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() == 0L) {
            return@withContext ApkValidationResult.Invalid("Downloaded APK file is missing or empty.")
        }

        val computedSha256 = computeFileSha256Hex(apkFile)
        if (!expectedSha256.isNullOrBlank()) {
            val expectedBytes = expectedSha256.trim().lowercase().toByteArray(Charsets.UTF_8)
            val actualBytes = computedSha256.lowercase().toByteArray(Charsets.UTF_8)
            if (!cryptoManager.constantTimeEquals(expectedBytes, actualBytes)) {
                return@withContext ApkValidationResult.Invalid(
                    "APK SHA-256 checksum mismatch. Expected $expectedSha256 but got $computedSha256.",
                )
            }
        }

        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return@withContext ApkValidationResult.Invalid("Unable to parse APK package archive.")

        val archivePackage = archiveInfo.packageName
        if (archivePackage !in ALLOWED_PACKAGES) {
            return@withContext ApkValidationResult.Invalid(
                "APK package name '$archivePackage' does not match MAXIM.",
            )
        }

        val installedSigners = getInstalledSigningDigests(pm)
        val archiveSigners = archiveInfo.signingInfo?.apkContentsSigners
            ?.map { cryptoManager.sha256(it.toByteArray()).toHex() }
            .orEmpty()

        if (archiveSigners.isEmpty()) {
            return@withContext ApkValidationResult.Invalid("APK archive contains no signing certificates.")
        }
        if (installedSigners.isNotEmpty() && archiveSigners.none { it in installedSigners }) {
            return@withContext ApkValidationResult.Invalid(
                "APK signing certificate does not match the currently installed MAXIM signature.",
            )
        }

        ApkValidationResult.Valid(
            packageName = archivePackage,
            versionName = archiveInfo.versionName.orEmpty(),
            sha256Hex = computedSha256,
        )
    }

    private fun getInstalledSigningDigests(pm: PackageManager): Set<String> {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, flags)
        }
        return installedInfo.signingInfo?.apkContentsSigners
            ?.map { cryptoManager.sha256(it.toByteArray()).toHex() }
            ?.toSet()
            .orEmpty()
    }

    private fun computeFileSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8_192)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    companion object {
        val ALLOWED_PACKAGES = setOf("com.maxim.jarvis", "com.maxim.jarvis.debug")
    }
}
