package com.maxim.jarvis.core.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.maxim.jarvis.core.common.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralized notification channel registrar and builder/dispatcher for MAXIM alerts,
 * foreground services, downloads, updates, and reminders.
 */
@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val notificationManager = NotificationManagerCompat.from(context)
    private val alertIdCounter = AtomicInteger(Constants.NotificationIds.ASSISTANT_ALERT_BASE)

    init {
        ensureChannelsCreated()
    }

    /**
     * Registers all MAXIM notification channels on Android 8.0+ (API 26+).
     */
    fun ensureChannelsCreated() {
        val systemManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = listOf(
            NotificationChannel(
                Constants.NotificationChannels.ASSISTANT,
                "Assistant & Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Assistant responses, task completions, and scheduled reminders."
                enableVibration(true)
            },
            NotificationChannel(
                Constants.NotificationChannels.VOICE,
                "Voice Assistant",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent status while MAXIM voice pipeline is active."
                setShowBadge(false)
            },
            NotificationChannel(
                Constants.NotificationChannels.DOWNLOADS,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Progress for local AI models, plugins, and update packages."
                setShowBadge(false)
            },
            NotificationChannel(
                Constants.NotificationChannels.UPDATES,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifications when a new MAXIM release is available."
            },
        )
        systemManager.createNotificationChannels(channels)
    }

    /**
     * Returns `true` when notifications are enabled for the app and `POST_NOTIFICATIONS`
     * is granted on Android 13+ (API 33+).
     */
    fun hasNotificationPermission(): Boolean {
        if (!notificationManager.areNotificationsEnabled()) {
            return false
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Displays an assistant alert notification on [Constants.NotificationChannels.ASSISTANT].
     *
     * @return `true` if posted, `false` if blocked by missing permission or system settings.
     */
    @SuppressLint("MissingPermission")
    fun showAssistantNotification(
        title: String,
        message: String,
        // Use a constant sentinel so Kotlin's $default synthetic does not touch alertIdCounter on unconstructed mocks.
        notificationId: Int = Int.MIN_VALUE,
        deepLinkRoute: String? = null,
        ongoing: Boolean = false,
    ): Boolean {
        val resolvedNotificationId = if (notificationId == Int.MIN_VALUE) {
            alertIdCounter.getAndIncrement()
        } else {
            notificationId
        }
        ensureChannelsCreated()
        if (!hasNotificationPermission()) {
            Timber.w("Skipping assistant notification '%s': POST_NOTIFICATIONS not granted", title)
            return false
        }

        val notification = NotificationCompat.Builder(context, Constants.NotificationChannels.ASSISTANT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setContentIntent(createLaunchPendingIntent(resolvedNotificationId, deepLinkRoute))
            .build()

        notificationManager.notify(resolvedNotificationId, notification)
        return true
    }

    /**
     * Builds a foreground-service notification for the active voice assistant pipeline.
     */
    fun buildVoiceServiceNotification(
        title: String = "${Constants.ASSISTANT_NAME} Voice",
        statusText: String = "Listening...",
        isListening: Boolean = true,
    ): Notification {
        ensureChannelsCreated()
        return NotificationCompat.Builder(context, Constants.NotificationChannels.VOICE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(statusText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(!isListening)
            .setContentIntent(createLaunchPendingIntent(Constants.NotificationIds.VOICE_SERVICE, "voice"))
            .build()
    }

    /**
     * Builds a progress notification for model, plugin, or APK downloads.
     */
    fun buildDownloadNotification(
        title: String,
        progress: Int,
        maxProgress: Int = 100,
        indeterminate: Boolean = false,
        statusText: String? = null,
    ): Notification {
        ensureChannelsCreated()
        val clampedProgress = progress.coerceIn(0, maxProgress.coerceAtLeast(1))
        val text = statusText ?: if (indeterminate) "Downloading..." else "$clampedProgress%"
        return NotificationCompat.Builder(context, Constants.NotificationChannels.DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(maxProgress, clampedProgress, indeterminate)
            .setContentIntent(createLaunchPendingIntent(Constants.NotificationIds.DOWNLOAD_SERVICE, "downloads"))
            .build()
    }

    /**
     * Posts or updates a download progress notification when notification permission is granted.
     */
    @SuppressLint("MissingPermission")
    fun showDownloadProgressNotification(
        notificationId: Int,
        title: String,
        progress: Int,
        maxProgress: Int = 100,
        indeterminate: Boolean = false,
        statusText: String? = null,
    ): Boolean {
        if (!hasNotificationPermission()) return false
        val notification = buildDownloadNotification(
            title = title,
            progress = progress,
            maxProgress = maxProgress,
            indeterminate = indeterminate,
            statusText = statusText,
        )
        notificationManager.notify(notificationId, notification)
        return true
    }

    /**
     * Displays an update-available notification on [Constants.NotificationChannels.UPDATES].
     */
    @SuppressLint("MissingPermission")
    fun showUpdateNotification(
        versionName: String,
        releaseNotes: String? = null,
        notificationId: Int = Constants.NotificationIds.UPDATE_AVAILABLE,
    ): Boolean {
        ensureChannelsCreated()
        if (!hasNotificationPermission()) {
            Timber.w("Skipping update notification for %s: POST_NOTIFICATIONS not granted", versionName)
            return false
        }

        val body = releaseNotes?.takeIf { it.isNotBlank() }
            ?: "Version $versionName is ready to download in Update Center."

        val notification = NotificationCompat.Builder(context, Constants.NotificationChannels.UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("${Constants.APP_NAME} $versionName Available")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(notificationId, "update_center"))
            .build()

        notificationManager.notify(notificationId, notification)
        return true
    }

    /**
     * Displays a scheduled reminder notification on [Constants.NotificationChannels.ASSISTANT].
     */
    @SuppressLint("MissingPermission")
    fun showReminderNotification(
        reminderId: String,
        title: String,
        message: String,
        notificationId: Int = reminderNotificationId(reminderId),
    ): Boolean {
        ensureChannelsCreated()
        if (!hasNotificationPermission()) {
            Timber.w("Skipping reminder notification '%s': POST_NOTIFICATIONS not granted", reminderId)
            return false
        }

        val body = message.ifBlank { title }
        val notification = NotificationCompat.Builder(context, Constants.NotificationChannels.ASSISTANT)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(notificationId, "automation"))
            .build()

        notificationManager.notify(notificationId, notification)
        return true
    }

    /**
     * Cancels a previously posted notification by [notificationId].
     */
    fun cancelNotification(notificationId: Int) {
        notificationManager.cancel(notificationId)
    }

    private fun createLaunchPendingIntent(
        requestCode: Int,
        deepLinkRoute: String?,
    ): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return null
        launchIntent.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (!deepLinkRoute.isNullOrBlank()) {
            launchIntent.putExtra(EXTRA_DEEP_LINK_ROUTE, deepLinkRoute)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val EXTRA_DEEP_LINK_ROUTE = "extra_maxim_deep_link_route"

        fun reminderNotificationId(reminderId: String): Int =
            Constants.NotificationIds.ASSISTANT_ALERT_BASE + (reminderId.hashCode() and 0x0FFF)
    }
}
