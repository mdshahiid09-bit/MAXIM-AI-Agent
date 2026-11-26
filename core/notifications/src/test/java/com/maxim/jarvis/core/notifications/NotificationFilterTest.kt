package com.maxim.jarvis.core.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    @Test
    fun `quiet hours handles overnight wrap around window`() {
        assertTrue(NotificationFilterPolicy.isWithinQuietHours(23, 22, 7))
        assertTrue(NotificationFilterPolicy.isWithinQuietHours(0, 22, 7))
        assertTrue(NotificationFilterPolicy.isWithinQuietHours(6, 22, 7))
        assertFalse(NotificationFilterPolicy.isWithinQuietHours(7, 22, 7))
        assertFalse(NotificationFilterPolicy.isWithinQuietHours(14, 22, 7))
    }

    @Test
    fun `quiet hours handles daytime window and disabled state`() {
        assertTrue(NotificationFilterPolicy.isWithinQuietHours(13, 12, 15))
        assertFalse(NotificationFilterPolicy.isWithinQuietHours(15, 12, 15))
        assertFalse(NotificationFilterPolicy.isWithinQuietHours(23, null, null))
        assertFalse(NotificationFilterPolicy.isWithinQuietHours(23, 10, 10))
    }

    @Test
    fun `bridge filters by package allowlist quiet hours and ongoing flag`() {
        val bridge = NotificationListenerBridge()
        bridge.setAllowedPackages(setOf("com.example.chat"))
        bridge.setQuietHours(startHour = 22, endHour = 6)
        bridge.setIgnoreOngoing(true)

        val blockedPackage = bridge.onNotificationPosted(
            CapturedNotification(
                key = "1",
                packageName = "com.example.other",
                appName = "Other",
                title = "Hello",
                text = "Ignored app",
            ),
            currentHour = 12,
        )
        assertNull(blockedPackage)

        val ongoingBlocked = bridge.onNotificationPosted(
            CapturedNotification(
                key = "2",
                packageName = "com.example.chat",
                appName = "Chat",
                title = "Call",
                text = "Ongoing",
                isOngoing = true,
            ),
            currentHour = 12,
        )
        assertNull(ongoingBlocked)

        val quietBlocked = bridge.onNotificationPosted(
            CapturedNotification(
                key = "3",
                packageName = "com.example.chat",
                appName = "Chat",
                title = "Ping",
                text = "During quiet hours",
            ),
            currentHour = 23,
        )
        assertNull(quietBlocked)

        val allowed = bridge.onNotificationPosted(
            CapturedNotification(
                key = "4",
                packageName = "com.example.chat",
                appName = "Chat",
                title = "Alice",
                text = "Are we still on for 3pm?",
            ),
            currentHour = 12,
        )
        assertNotNull(allowed)
        assertFalse(allowed!!.isSensitiveRedacted)
        assertEquals(1, bridge.capturedNotifications.value.size)
    }

    @Test
    fun `sensitive OTP notifications are redacted when redaction is enabled`() {
        val bridge = NotificationListenerBridge()
        bridge.setSensitiveRedactionEnabled(true)

        val captured = bridge.onNotificationPosted(
            CapturedNotification(
                key = "otp-1",
                packageName = "com.bank.app",
                appName = "Bank",
                title = "Verification Code",
                text = "Your OTP is 492817. Do not share it.",
                subText = "492817",
            ),
            currentHour = 14,
        )

        assertNotNull(captured)
        assertTrue(captured!!.isSensitiveRedacted)
        assertEquals(NotificationFilterPolicy.REDACTED_PLACEHOLDER, captured.text)
        assertNull(captured.subText)
    }
}
