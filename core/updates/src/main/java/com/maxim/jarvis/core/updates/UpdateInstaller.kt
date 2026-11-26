package com.maxim.jarvis.core.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Outcome of attempting to launch Android's package installer for a verified update APK.
 */
sealed interface InstallLaunchResult {
    data object LaunchedInstaller : InstallLaunchResult
    data object PermissionRequired : InstallLaunchResult
    data class Failed(val reason: String) : InstallLaunchResult
}

/**
 * Launches Android's system package installer UI via [FileProvider] after checking
 * `canRequestPackageInstalls()`. Never attempts or claims silent installation.
 */
@Singleton
class UpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun canRequestPackageInstalls(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(): Boolean = try {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (t: Throwable) {
        Timber.e(t, "Failed to open unknown app sources settings")
        false
    }

    fun launchInstaller(apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return InstallLaunchResult.Failed("Update APK file not found at ${apkFile.absolutePath}")
        }

        if (!canRequestPackageInstalls()) {
            return InstallLaunchResult.PermissionRequired
        }

        return try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LaunchedInstaller
        } catch (t: Throwable) {
            Timber.e(t, "Failed to launch Android package installer")
            InstallLaunchResult.Failed(t.message ?: "Unable to launch Android package installer.")
        }
    }

    companion object {
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
