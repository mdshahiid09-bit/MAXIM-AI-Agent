package com.maxim.jarvis.core.integrations

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Availability state of the Shizuku privileged bridge on the current device.
 */
enum class ShizukuAvailability {
    NOT_INSTALLED,
    INSTALLED_SERVICE_UNAVAILABLE,
    AVAILABLE,
}

/**
 * Snapshot of Shizuku package and binder/provider status.
 */
data class ShizukuStatus(
    val availability: ShizukuAvailability,
    val isPackageInstalled: Boolean,
    val versionName: String? = null,
    val isServiceReachable: Boolean = false,
)

/**
 * Detects Shizuku (`moe.shizuku.privileged.api`) installation and service availability
 * using standard Android [PackageManager] and provider queries without bypassing platform security.
 */
@Singleton
class ShizukuBridge @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _status = MutableStateFlow(queryStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    /**
     * Refreshes and returns the current [ShizukuStatus].
     */
    fun refreshStatus(): ShizukuStatus {
        val updated = queryStatus()
        _status.value = updated
        return updated
    }

    /**
     * Returns the latest [ShizukuStatus] without mutating the flow.
     */
    fun getStatus(): ShizukuStatus = queryStatus()

    /**
     * Returns an [Intent] to open Shizuku if installed, or its Play Store / release page otherwise.
     */
    fun getLaunchOrInstallIntent(): Intent {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            return launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://shizuku.rikka.app/"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun queryStatus(): ShizukuStatus {
        val packageInfo = getPackageInfoOrNull(SHIZUKU_PACKAGE)
        if (packageInfo == null) {
            return ShizukuStatus(
                availability = ShizukuAvailability.NOT_INSTALLED,
                isPackageInstalled = false,
            )
        }

        val serviceReachable = isShizukuProviderReachable() || isShizukuBinderAliveViaReflection()
        val availability = if (serviceReachable) {
            ShizukuAvailability.AVAILABLE
        } else {
            ShizukuAvailability.INSTALLED_SERVICE_UNAVAILABLE
        }

        return ShizukuStatus(
            availability = availability,
            isPackageInstalled = true,
            versionName = packageInfo.versionName,
            isServiceReachable = serviceReachable,
        )
    }

    @Suppress("DEPRECATION")
    private fun getPackageInfoOrNull(packageName: String) = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            context.packageManager.getPackageInfo(packageName, 0)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (t: Throwable) {
        Timber.w(t, "Failed to query package info for %s", packageName)
        null
    }

    @Suppress("DEPRECATION")
    private fun isShizukuProviderReachable(): Boolean = try {
        val providerInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveContentProvider(
                SHIZUKU_PROVIDER_AUTHORITY,
                PackageManager.ComponentInfoFlags.of(0),
            )
        } else {
            context.packageManager.resolveContentProvider(SHIZUKU_PROVIDER_AUTHORITY, 0)
        }
        providerInfo != null && providerInfo.enabled
    } catch (t: Throwable) {
        Timber.d(t, "Shizuku provider check failed")
        false
    }

    private fun isShizukuBinderAliveViaReflection(): Boolean = try {
        val clazz = Class.forName("rikka.shizuku.Shizuku")
        val method = clazz.getMethod("pingBinder")
        (method.invoke(null) as? Boolean) == true
    } catch (_: Throwable) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_PROVIDER_AUTHORITY = "moe.shizuku.privileged.api.shizuku"
    }
}
