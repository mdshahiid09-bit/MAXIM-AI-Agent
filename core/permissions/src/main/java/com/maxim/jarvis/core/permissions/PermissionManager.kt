package com.maxim.jarvis.core.permissions

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All runtime and special system permissions managed by MAXIM.
 */
enum class MaximPermission {
    Microphone,
    Camera,
    Notifications,
    Contacts,
    Location,
    Storage,
    Bluetooth,
    Accessibility,
    NotificationListener,
    InstallPackages,
    ExactAlarm,
}

/**
 * Detailed authorization state for a [MaximPermission].
 */
enum class PermissionStatus {
    GRANTED,
    DENIED,
    NOT_REQUESTED,
    PERMANENTLY_DENIED,
}

/**
 * Classification separating Android runtime dialog permissions from System Settings special access.
 */
enum class PermissionCategory {
    RUNTIME,
    SPECIAL,
}

/**
 * UI-ready snapshot describing a single [MaximPermission].
 */
data class PermissionItemState(
    val permission: MaximPermission,
    val title: String,
    val description: String,
    val status: PermissionStatus,
    val category: PermissionCategory,
    val runtimePermissions: List<String>,
    val hasSettingsShortcut: Boolean,
)

/**
 * Central manager for runtime and special permissions across Android 9–15 (API 28–35).
 */
@Singleton
class PermissionManager internal constructor(
    private val context: Context,
    private val preferences: SharedPreferences,
    private val sdkVersionProvider: () -> Int,
    private val runtimeGrantChecker: (String) -> Boolean,
    private val specialPermissionChecker: (MaximPermission) -> Boolean,
    private val rationaleChecker: (Activity, String) -> Boolean,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        context = context.applicationContext,
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        sdkVersionProvider = { Build.VERSION.SDK_INT },
        runtimeGrantChecker = { permission ->
            ContextCompat.checkSelfPermission(context.applicationContext, permission) ==
                PackageManager.PERMISSION_GRANTED
        },
        specialPermissionChecker = { maximPermission ->
            checkSpecialPermissionSystemState(context.applicationContext, maximPermission)
        },
        rationaleChecker = { activity, permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        },
    ) {
        registerForegroundActivityTracker(context.applicationContext)
    }

    @Volatile
    private var currentActivityRef: WeakReference<Activity>? = null

    private fun registerForegroundActivityTracker(appContext: Context) {
        val application = appContext as? Application ?: return
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

                override fun onActivityStarted(activity: Activity) {
                    currentActivityRef = WeakReference(activity)
                }

                override fun onActivityResumed(activity: Activity) {
                    currentActivityRef = WeakReference(activity)
                }

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) {
                    if (currentActivityRef?.get() === activity) {
                        currentActivityRef = null
                    }
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) {
                    if (currentActivityRef?.get() === activity) {
                        currentActivityRef = null
                    }
                }
            },
        )
    }

    /**
     * Returns `true` when [permission] is currently authorized on this device.
     */
    fun isGranted(permission: MaximPermission): Boolean {
        val sdkInt = sdkVersionProvider()
        return when (permission) {
            MaximPermission.Microphone ->
                runtimeGrantChecker(Manifest.permission.RECORD_AUDIO)

            MaximPermission.Camera ->
                runtimeGrantChecker(Manifest.permission.CAMERA)

            MaximPermission.Contacts ->
                runtimeGrantChecker(Manifest.permission.READ_CONTACTS)

            MaximPermission.Notifications -> {
                val runtimeOk = if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                    @SuppressLint("InlinedApi")
                    val postPerm = Manifest.permission.POST_NOTIFICATIONS
                    runtimeGrantChecker(postPerm)
                } else {
                    true
                }
                runtimeOk && specialPermissionChecker(MaximPermission.Notifications)
            }

            MaximPermission.Location ->
                runtimeGrantChecker(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    runtimeGrantChecker(Manifest.permission.ACCESS_COARSE_LOCATION)

            MaximPermission.Storage -> {
                val required = runtimePermissionsForSdk(MaximPermission.Storage, sdkInt)
                required.isEmpty() || required.all(runtimeGrantChecker)
            }

            MaximPermission.Bluetooth -> {
                val required = runtimePermissionsForSdk(MaximPermission.Bluetooth, sdkInt)
                required.isEmpty() || required.all(runtimeGrantChecker)
            }

            MaximPermission.Accessibility,
            MaximPermission.NotificationListener,
            MaximPermission.InstallPackages,
            MaximPermission.ExactAlarm ->
                specialPermissionChecker(permission)
        }
    }

    /**
     * Returns `true` if Android recommends displaying an educational rationale before prompting
     * the user for [permission]. Uses [activity] when supplied or falls back to the current resumed activity.
     */
    @JvmOverloads
    fun shouldShowRationale(
        permission: MaximPermission,
        activity: Activity? = null,
    ): Boolean {
        if (isSpecialPermission(permission) || isGranted(permission)) {
            return false
        }
        val hostActivity = activity ?: currentActivityRef?.get() ?: return false
        val runtimePerms = getRuntimePermissions(permission)
        if (runtimePerms.isEmpty()) return false

        return runtimePerms.any { perm ->
            !runtimeGrantChecker(perm) && rationaleChecker(hostActivity, perm)
        }
    }

    /**
     * Returns a concise user-facing display title for [permission].
     */
    fun getDisplayName(permission: MaximPermission): String = when (permission) {
        MaximPermission.Microphone -> "Microphone"
        MaximPermission.Camera -> "Camera"
        MaximPermission.Notifications -> "Notifications"
        MaximPermission.Contacts -> "Contacts"
        MaximPermission.Location -> "Location"
        MaximPermission.Storage -> "Photos & Files"
        MaximPermission.Bluetooth -> "Bluetooth / Nearby Devices"
        MaximPermission.Accessibility -> "Accessibility Automation"
        MaximPermission.NotificationListener -> "Notification Listener"
        MaximPermission.InstallPackages -> "Install App Updates"
        MaximPermission.ExactAlarm -> "Exact Alarms & Reminders"
    }

    /**
     * Returns a user-facing rationale explaining why MAXIM requests [permission].
     */
    fun getDescription(permission: MaximPermission): String = when (permission) {
        MaximPermission.Microphone ->
            "Allows MAXIM to listen to your voice commands, transcribe speech, and power hands-free assistant conversations."

        MaximPermission.Camera ->
            "Lets MAXIM capture photos for visual Q&A, document scanning, QR reading, and toggle camera flashlight actions."

        MaximPermission.Notifications ->
            "Enables MAXIM to deliver reminder alerts, download progress updates, new release notices, and voice session status."

        MaximPermission.Contacts ->
            "Lets MAXIM look up contact names and numbers when you ask it to initiate calls or address contacts by voice."

        MaximPermission.Location ->
            "Allows MAXIM to provide local weather, navigation links, and location-aware assistant context when requested."

        MaximPermission.Storage ->
            "Grants read access to shared media and downloaded files so MAXIM can analyze attachments and manage local AI models."

        MaximPermission.Bluetooth ->
            "Allows MAXIM to connect with nearby Bluetooth audio headsets and inspect connected device state on demand."

        MaximPermission.Accessibility ->
            "Enables MAXIM's automation assistant to read active screen context and perform hands-free UI gestures and navigation."

        MaximPermission.NotificationListener ->
            "Lets MAXIM summarize incoming notifications, filter noisy alerts, and read important messages aloud during hands-free mode."

        MaximPermission.InstallPackages ->
            "Allows MAXIM to launch Android's package installer for verified app updates downloaded inside the Update Center."

        MaximPermission.ExactAlarm ->
            "Ensures scheduled MAXIM reminders and time-based automation routines fire reliably at the exact requested minute."
    }

    /**
     * Returns a system Settings [Intent] targeting [permission], or `null` if no settings screen
     * applies on the current Android API level (e.g. [MaximPermission.ExactAlarm] below API 31).
     */
    fun getSettingsIntent(permission: MaximPermission): Intent? {
        val sdkInt = sdkVersionProvider()
        val intent = when (permission) {
            MaximPermission.Microphone,
            MaximPermission.Camera,
            MaximPermission.Contacts,
            MaximPermission.Location,
            MaximPermission.Storage,
            MaximPermission.Bluetooth ->
                appDetailsSettingsIntent()

            MaximPermission.Notifications ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }

            MaximPermission.Accessibility ->
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

            MaximPermission.NotificationListener ->
                buildNotificationListenerIntent(sdkInt)

            MaximPermission.InstallPackages ->
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }

            MaximPermission.ExactAlarm -> {
                if (sdkInt < Build.VERSION_CODES.S) {
                    return null
                }
                @SuppressLint("InlinedApi")
                val action = Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                Intent(action).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            }
        }
        return intent
    }

    /**
     * Launches the appropriate system Settings screen for [permission].
     * Falls back to MAXIM's App Info screen if an OEM settings screen is unavailable.
     */
    @JvmOverloads
    fun openSettings(
        permission: MaximPermission,
        activity: Activity? = null,
    ): Boolean {
        val targetIntent = getSettingsIntent(permission) ?: return false
        markRequested(permission)

        val launchHost = activity ?: currentActivityRef?.get() ?: context
        val preparedIntent = Intent(targetIntent).apply {
            if (launchHost !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return try {
            launchHost.startActivity(preparedIntent)
            true
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "Primary settings intent unavailable for %s; trying app details fallback", permission.name)
            try {
                val fallback = appDetailsSettingsIntent().apply {
                    if (launchHost !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                launchHost.startActivity(fallback)
                true
            } catch (fallbackError: ActivityNotFoundException) {
                Timber.e(fallbackError, "Failed to open settings screen for %s", permission.name)
                false
            }
        }
    }

    /**
     * Returns the underlying Android runtime manifest permission strings for [permission] on the active SDK.
     */
    fun getRuntimePermissions(permission: MaximPermission): List<String> =
        runtimePermissionsForSdk(permission, sdkVersionProvider())

    /**
     * Returns `true` if [permission] is managed in System Settings rather than via a runtime system dialog.
     */
    fun isSpecialPermission(permission: MaximPermission): Boolean = when (permission) {
        MaximPermission.Accessibility,
        MaximPermission.NotificationListener,
        MaximPermission.InstallPackages,
        MaximPermission.ExactAlarm -> true

        MaximPermission.Notifications ->
            sdkVersionProvider() < Build.VERSION_CODES.TIRAMISU

        MaximPermission.Bluetooth ->
            sdkVersionProvider() < Build.VERSION_CODES.S

        MaximPermission.Microphone,
        MaximPermission.Camera,
        MaximPermission.Contacts,
        MaximPermission.Location,
        MaximPermission.Storage -> false
    }

    /**
     * Records that the user has been prompted for or navigated to settings for [permission].
     */
    fun markRequested(permission: MaximPermission) {
        preferences.edit()
            .putBoolean(requestedPreferenceKey(permission), true)
            .apply()
    }

    /**
     * Returns `true` if [permission] has previously been requested by MAXIM.
     */
    fun wasRequested(permission: MaximPermission): Boolean =
        preferences.getBoolean(requestedPreferenceKey(permission), false)

    /**
     * Computes the full [PermissionStatus] (`GRANTED`, `DENIED`, `NOT_REQUESTED`, or `PERMANENTLY_DENIED`).
     */
    @JvmOverloads
    fun getStatus(
        permission: MaximPermission,
        activity: Activity? = null,
    ): PermissionStatus {
        if (isGranted(permission)) {
            return PermissionStatus.GRANTED
        }

        val wasPreviouslyRequested = wasRequested(permission)
        if (isSpecialPermission(permission)) {
            return if (wasPreviouslyRequested) PermissionStatus.DENIED else PermissionStatus.NOT_REQUESTED
        }

        val hostActivity = activity ?: currentActivityRef?.get()
        if (hostActivity != null && shouldShowRationale(permission, hostActivity)) {
            return PermissionStatus.DENIED
        }

        if (!wasPreviouslyRequested) {
            return PermissionStatus.NOT_REQUESTED
        }

        // If previously requested, not granted, and rationale is false while an Activity is present,
        // Android will no longer display the system dialog ("Don't ask again" / double-denied).
        return if (hostActivity != null) {
            PermissionStatus.PERMANENTLY_DENIED
        } else {
            PermissionStatus.DENIED
        }
    }

    /**
     * Returns the current UI snapshot list across every [MaximPermission] entry.
     */
    @JvmOverloads
    fun getAllPermissionStates(activity: Activity? = null): List<PermissionItemState> =
        MaximPermission.entries.map { permission ->
            val special = isSpecialPermission(permission)
            PermissionItemState(
                permission = permission,
                title = getDisplayName(permission),
                description = getDescription(permission),
                status = getStatus(permission, activity),
                category = if (special) PermissionCategory.SPECIAL else PermissionCategory.RUNTIME,
                runtimePermissions = getRuntimePermissions(permission),
                hasSettingsShortcut = getSettingsIntent(permission) != null,
            )
        }

    private fun buildNotificationListenerIntent(sdkInt: Int): Intent {
        if (sdkInt >= Build.VERSION_CODES.R) {
            val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context.packageName, NOTIFICATION_LISTENER_SERVICE_CLASS).flattenToString(),
                )
            }
            if (detailIntent.resolveActivity(context.packageManager) != null) {
                return detailIntent
            }
        }
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    private fun appDetailsSettingsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }

    private fun requestedPreferenceKey(permission: MaximPermission): String =
        "$KEY_REQUESTED_PREFIX${permission.name}"

    companion object {
        private const val PREFS_NAME = "maxim_permission_prefs"
        private const val KEY_REQUESTED_PREFIX = "requested_"
        private const val NOTIFICATION_LISTENER_SERVICE_CLASS =
            "com.maxim.jarvis.core.notifications.MaximNotificationListenerService"

        @SuppressLint("InlinedApi")
        internal fun runtimePermissionsForSdk(
            permission: MaximPermission,
            sdkInt: Int,
        ): List<String> = when (permission) {
            MaximPermission.Microphone -> listOf(Manifest.permission.RECORD_AUDIO)
            MaximPermission.Camera -> listOf(Manifest.permission.CAMERA)
            MaximPermission.Contacts -> listOf(Manifest.permission.READ_CONTACTS)
            MaximPermission.Notifications -> {
                if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    emptyList()
                }
            }

            MaximPermission.Location -> listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )

            MaximPermission.Storage -> when {
                sdkInt >= Build.VERSION_CODES.TIRAMISU -> listOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO,
                )

                sdkInt >= Build.VERSION_CODES.Q -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                else -> listOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            }

            MaximPermission.Bluetooth -> {
                if (sdkInt >= Build.VERSION_CODES.S) {
                    listOf(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    emptyList()
                }
            }

            MaximPermission.Accessibility,
            MaximPermission.NotificationListener,
            MaximPermission.InstallPackages,
            MaximPermission.ExactAlarm -> emptyList()
        }

        private fun checkSpecialPermissionSystemState(
            context: Context,
            permission: MaximPermission,
        ): Boolean = when (permission) {
            MaximPermission.Notifications ->
                NotificationManagerCompat.from(context).areNotificationsEnabled()

            MaximPermission.Accessibility ->
                isAccessibilityServiceEnabled(context)

            MaximPermission.NotificationListener ->
                NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)

            MaximPermission.InstallPackages ->
                context.packageManager.canRequestPackageInstalls()

            MaximPermission.ExactAlarm -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    alarmManager?.canScheduleExactAlarms() == true
                } else {
                    true
                }
            }

            MaximPermission.Microphone,
            MaximPermission.Camera,
            MaximPermission.Contacts,
            MaximPermission.Location,
            MaximPermission.Storage,
            MaximPermission.Bluetooth -> false
        }

        private fun isAccessibilityServiceEnabled(context: Context): Boolean {
            val accessibilityManager =
                context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val enabledByManager = accessibilityManager
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info -> info.resolveInfo?.serviceInfo?.packageName == context.packageName }
                ?: false
            if (enabledByManager) return true

            return try {
                val enabledFlag = Settings.Secure.getInt(
                    context.contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0,
                )
                if (enabledFlag != 1) return false

                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()

                val expectedPrefix = "${context.packageName}/"
                enabledServices.split(':').any { entry ->
                    entry.startsWith(expectedPrefix)
                }
            } catch (e: SecurityException) {
                Timber.w(e, "Unable to query accessibility secure settings")
                false
            }
        }
    }
}
