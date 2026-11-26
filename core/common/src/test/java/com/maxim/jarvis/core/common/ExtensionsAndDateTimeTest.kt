package com.maxim.jarvis.core.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionsAndDateTimeTest {

    @Test
    fun `string extensions format validate and mask correctly`() {
        assertEquals("fallback", "   ".orDefaultIfBlank("fallback"))
        assertEquals("Maxim AI", "  Maxim   AI \n ".normalizeWhitespace())
        assertEquals("Hello...", "Hello World".truncate(8))
        assertEquals("sk-1***********cdef", "sk-1234567890abcdef".maskSecret())
        assertTrue("https://api.openai.com/v1".isValidHttpUrl())
        assertFalse("ftp://example.com".isValidHttpUrl())
        assertFalse("not a url".isValidHttpUrl())
    }

    @Test
    fun `numeric and list helpers work accurately`() {
        assertEquals("0 B", 0L.formatFileSize())
        assertEquals("1.5 KB", 1536L.formatFileSize())
        assertEquals("02:05", 125_000L.formatElapsedDuration())
        assertEquals("01:01:05", 3_665_000L.formatElapsedDuration())

        val items = listOf("a", "b", "c")
        assertEquals(listOf("a", "B", "c"), items.replaceFirst({ it == "b" }) { it.uppercase() })
        assertEquals(listOf("a", "b", "c", "d"), items.upsert("d") { it == "d" })
        assertEquals(listOf("a", "B", "c"), items.upsert("B") { it.equals("b", ignoreCase = true) })
    }

    @Test
    fun `retryWithBackoff retries transient errors and stops on cancellation`() = runTest {
        var attempts = 0
        val result = retryWithBackoff(times = 3, initialDelayMs = 1L) {
            attempts++
            if (attempts < 3) throw IllegalStateException("transient")
            "recovered"
        }
        assertEquals("recovered", result)
        assertEquals(3, attempts)

        var cancelled = false
        try {
            retryWithBackoff(times = 3, initialDelayMs = 1L) {
                throw CancellationException("stop")
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }

    @Test
    fun `dateTimeUtil formats relative times and day headers deterministically`() {
        val zone = TimeZone.UTC
        val now = Instant.parse("2026-11-26T12:00:00Z")

        assertEquals("Just now", DateTimeUtil.formatRelativeTime(now.toEpochMilliseconds() - 20_000L, now, zone))
        assertEquals("15m ago", DateTimeUtil.formatRelativeTime(now.toEpochMilliseconds() - 15 * 60_000L, now, zone))
        assertEquals("3h ago", DateTimeUtil.formatRelativeTime(now.toEpochMilliseconds() - 3 * 3_600_000L, now, zone))
        assertEquals("Yesterday", DateTimeUtil.formatRelativeTime(Instant.parse("2026-11-25T10:00:00Z").toEpochMilliseconds(), now, zone))
        assertEquals("Today", DateTimeUtil.formatDayGroupHeader(Instant.parse("2026-11-26T08:00:00Z").toEpochMilliseconds(), now, zone))
        assertEquals("Yesterday", DateTimeUtil.formatDayGroupHeader(Instant.parse("2026-11-25T23:59:00Z").toEpochMilliseconds(), now, zone))

        val iso = DateTimeUtil.formatIso8601(now.toEpochMilliseconds())
        assertNotNull(DateTimeUtil.parseIso8601OrNull(iso))
        assertNull(DateTimeUtil.parseIso8601OrNull("invalid-timestamp"))
    }
}
