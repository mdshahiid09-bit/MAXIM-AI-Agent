package com.maxim.jarvis.core.notifications

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot of a system notification captured by `MaximNotificationListenerService`.
 */
data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val subText: String? = null,
    val category: String? = null,
    val postedAt: Long = System.currentTimeMillis(),
    val isOngoing: Boolean = false,
    val isSensitiveRedacted: Boolean = false,
)

/**
 * Filtering and redaction rules applied to incoming system notifications.
 */
data class NotificationFilterConfig(
    val allowedPackages: Set<String> = emptySet(),
    val quietStartHour: Int? = null,
    val quietEndHour: Int? = null,
    val redactSensitiveContent: Boolean = true,
    val ignoreOngoing: Boolean = true,
)

/**
 * Pure filtering and redaction policy for captured system notifications.
 */
object NotificationFilterPolicy {

    const val REDACTED_PLACEHOLDER = "[Redacted for privacy]"

    private val sensitiveKeywordRegex = Regex(
        pattern = "\\b(otp|one[-\\s]?time\\s+password|verification\\s+code|security\\s+code|passcode|pin|password|cvv|2fa|mfa|auth\\s+code|login\\s+code)\\b",
        option = RegexOption.IGNORE_CASE,
    )

    private val numericCodeRegex = Regex("\\b\\d{4,8}\\b")

    /**
     * Returns `true` if [hourOfDay] (0..23) falls inside the `[quietStartHour, quietEndHour)` window.
     */
    fun isWithinQuietHours(
        hourOfDay: Int,
        quietStartHour: Int?,
        quietEndHour: Int?,
    ): Boolean {
        if (quietStartHour == null || quietEndHour == null) return false
        val hour = hourOfDay.coerceIn(0, 23)
        val start = quietStartHour.coerceIn(0, 23)
        val end = quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    /**
     * Returns `true` if a notification from [packageName] should be captured under [config] at [currentHour].
     */
    fun shouldCapture(
        packageName: String,
        isOngoing: Boolean,
        config: NotificationFilterConfig,
        currentHour: Int,
    ): Boolean {
        if (config.ignoreOngoing && isOngoing) {
            return false
        }
        if (config.allowedPackages.isNotEmpty() && packageName !in config.allowedPackages) {
            return false
        }
        if (isWithinQuietHours(currentHour, config.quietStartHour, config.quietEndHour)) {
            return false
        }
        return true
    }

    /**
     * Detects OTPs, passwords, PINs, and similar sensitive payloads.
     */
    fun isSensitive(
        title: String,
        text: String,
        category: String? = null,
    ): Boolean {
        val combined = "$title $text"
        if (sensitiveKeywordRegex.containsMatchIn(combined)) {
            return true
        }
        if (category.equals("secret", ignoreCase = true)) {
            return true
        }
        return numericCodeRegex.containsMatchIn(combined) &&
            (combined.contains("code", ignoreCase = true) || combined.contains("verify", ignoreCase = true))
    }

    /**
     * Applies sensitive-content redaction to [notification] when [NotificationFilterConfig.redactSensitiveContent] is enabled.
     */
    fun applyRedaction(
        notification: CapturedNotification,
        config: NotificationFilterConfig,
    ): CapturedNotification {
        if (!config.redactSensitiveContent) return notification
        return if (isSensitive(notification.title, notification.text, notification.category)) {
            notification.copy(
                text = REDACTED_PLACEHOLDER,
                subText = null,
                isSensitiveRedacted = true,
            )
        } else {
            notification
        }
    }
}

/**
 * In-memory reactive bridge between `MaximNotificationListenerService` and assistant/triage consumers.
 */
@Singleton
class NotificationListenerBridge @Inject constructor() {

    private val _capturedNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val capturedNotifications: StateFlow<List<CapturedNotification>> = _capturedNotifications.asStateFlow()

    private val _incomingNotifications = MutableSharedFlow<CapturedNotification>(extraBufferCapacity = 32)
    val incomingNotifications: SharedFlow<CapturedNotification> = _incomingNotifications.asSharedFlow()

    private val _filterConfig = MutableStateFlow(NotificationFilterConfig())
    val filterConfig: StateFlow<NotificationFilterConfig> = _filterConfig.asStateFlow()

    fun setAllowedPackages(packages: Set<String>) {
        _filterConfig.update { it.copy(allowedPackages = packages.map(String::trim).filter(String::isNotEmpty).toSet()) }
    }

    fun setQuietHours(startHour: Int?, endHour: Int?) {
        _filterConfig.update {
            it.copy(
                quietStartHour = startHour?.coerceIn(0, 23),
                quietEndHour = endHour?.coerceIn(0, 23),
            )
        }
    }

    fun setSensitiveRedactionEnabled(enabled: Boolean) {
        _filterConfig.update { it.copy(redactSensitiveContent = enabled) }
    }

    fun setIgnoreOngoing(ignore: Boolean) {
        _filterConfig.update { it.copy(ignoreOngoing = ignore) }
    }

    /**
     * Processes a newly posted system notification, applying allow-list, quiet-hours, and redaction rules.
     *
     * @return the captured (and possibly redacted) notification, or `null` if filtered out.
     */
    fun onNotificationPosted(
        notification: CapturedNotification,
        currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): CapturedNotification? {
        val config = _filterConfig.value
        if (!NotificationFilterPolicy.shouldCapture(notification.packageName, notification.isOngoing, config, currentHour)) {
            return null
        }

        val processed = NotificationFilterPolicy.applyRedaction(notification, config)
        _capturedNotifications.update { current ->
            (listOf(processed) + current.filterNot { it.key == processed.key }).take(MAX_CACHED_NOTIFICATIONS)
        }
        _incomingNotifications.tryEmit(processed)
        return processed
    }

    /**
     * Removes a notification by its system [key] when dismissed by the user or system.
     */
    fun onNotificationRemoved(key: String) {
        _capturedNotifications.update { current -> current.filterNot { it.key == key } }
    }

    /**
     * Clears all cached captured notifications.
     */
    fun clearAll() {
        _capturedNotifications.value = emptyList()
    }

    companion object {
        private const val MAX_CACHED_NOTIFICATIONS = 100
    }
}
