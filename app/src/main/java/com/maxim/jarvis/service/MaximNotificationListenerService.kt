package com.maxim.jarvis.service

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.maxim.jarvis.core.notifications.CapturedNotification
import com.maxim.jarvis.core.notifications.NotificationListenerBridge
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import timber.log.Timber

/**
 * System [NotificationListenerService] that forwards incoming and dismissed
 * notifications into [NotificationListenerBridge] for triage and voice readouts.
 */
class MaximNotificationListenerService : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface NotificationListenerEntryPoint {
        fun notificationListenerBridge(): NotificationListenerBridge
    }

    private val bridge: NotificationListenerBridge by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            NotificationListenerEntryPoint::class.java,
        ).notificationListenerBridge()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Timber.i("MaximNotificationListenerService connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Timber.i("MaximNotificationListenerService disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val notification = sbn.notification ?: return
        val extras = notification.extras

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val bodyText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val text = (bigText ?: bodyText).orEmpty()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        if (title.isBlank() && text.isBlank()) return

        val captured = CapturedNotification(
            key = sbn.key,
            packageName = pkg,
            appName = resolveAppName(pkg),
            title = title,
            text = text,
            subText = subText,
            category = notification.category,
            postedAt = sbn.postTime,
            isOngoing = sbn.isOngoing,
        )
        bridge.onNotificationPosted(captured)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        bridge.onNotificationRemoved(key)
    }

    private fun resolveAppName(pkg: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Throwable) {
            try {
                @Suppress("DEPRECATION")
                val appInfo = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Throwable) {
                pkg
            }
        }
    }
}
