package com.maxim.jarvis.core.common

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toLocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Date and time formatting utilities built on kotlinx-datetime and java.time.
 */
object DateTimeUtil {

    private fun timeFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    private fun shortDateFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

    private fun fullDateFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

    private fun dateTimeFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a", Locale.getDefault())

    fun now(): Instant = Clock.System.now()

    fun nowEpochMillis(): Long = Clock.System.now().toEpochMilliseconds()

    fun fromEpochMillis(epochMillis: Long): Instant = Instant.fromEpochMilliseconds(epochMillis)

    fun formatIso8601(epochMillis: Long): String =
        Instant.fromEpochMilliseconds(epochMillis).toString()

    fun parseIso8601OrNull(isoString: String): Instant? = try {
        Instant.parse(isoString.trim())
    } catch (_: Exception) {
        null
    }

    fun formatTime(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = formatTime(Instant.fromEpochMilliseconds(epochMillis), timeZone)

    fun formatTime(
        instant: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = timeFormatter().format(instant.toLocalDateTime(timeZone).toJavaLocalDateTime())

    fun formatDate(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = formatDate(Instant.fromEpochMilliseconds(epochMillis), timeZone)

    fun formatDate(
        instant: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = fullDateFormatter().format(instant.toLocalDateTime(timeZone).toJavaLocalDateTime())

    fun formatDateTime(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = formatDateTime(Instant.fromEpochMilliseconds(epochMillis), timeZone)

    fun formatDateTime(
        instant: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = dateTimeFormatter().format(instant.toLocalDateTime(timeZone).toJavaLocalDateTime())

    /**
     * Formats an epoch timestamp relative to [now] (e.g., "Just now", "5m ago", "Yesterday", "Nov 26").
     */
    fun formatRelativeTime(
        epochMillis: Long,
        now: Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val target = Instant.fromEpochMilliseconds(epochMillis)
        val delta = now - target
        val absSeconds = abs(delta.inWholeSeconds)

        if (absSeconds < 60L) {
            return "Just now"
        }

        val isFuture = delta.isNegative()
        val absMinutes = abs(delta.inWholeMinutes)
        if (absMinutes < 60L) {
            return if (isFuture) "In ${absMinutes}m" else "${absMinutes}m ago"
        }

        val absHours = abs(delta.inWholeHours)
        if (absHours < 24L) {
            val today = now.toLocalDateTime(timeZone).date
            val targetDate = target.toLocalDateTime(timeZone).date
            if (targetDate == today) {
                return if (isFuture) "In ${absHours}h" else "${absHours}h ago"
            }
        }

        val nowLocal = now.toLocalDateTime(timeZone)
        val targetLocal = target.toLocalDateTime(timeZone)
        val daysPast = targetLocal.date.daysUntil(nowLocal.date)

        return when {
            daysPast == 1 -> "Yesterday"
            daysPast == -1 -> "Tomorrow"
            daysPast in 2..6 -> "${daysPast}d ago"
            daysPast in -6..-2 -> "In ${-daysPast}d"
            targetLocal.year == nowLocal.year ->
                shortDateFormatter().format(targetLocal.toJavaLocalDateTime())
            else ->
                fullDateFormatter().format(targetLocal.toJavaLocalDateTime())
        }
    }

    /**
     * Returns a section header label suitable for grouping chat or activity items by date.
     */
    fun formatDayGroupHeader(
        epochMillis: Long,
        now: Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val targetLocal = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
        val nowLocal = now.toLocalDateTime(timeZone)
        return when (targetLocal.date.daysUntil(nowLocal.date)) {
            0 -> "Today"
            1 -> "Yesterday"
            -1 -> "Tomorrow"
            else -> {
                if (targetLocal.year == nowLocal.year) {
                    shortDateFormatter().format(targetLocal.toJavaLocalDateTime())
                } else {
                    fullDateFormatter().format(targetLocal.toJavaLocalDateTime())
                }
            }
        }
    }
}
