package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Recurrence schedule for a user reminder.
 */
enum class RepeatInterval(
    val storageKey: String,
    val displayName: String,
) {
    None("none", "Does not repeat"),
    Hourly("hourly", "Hourly"),
    Daily("daily", "Daily"),
    Weekly("weekly", "Weekly"),
    Monthly("monthly", "Monthly");

    companion object {
        fun fromStorageKey(key: String?): RepeatInterval =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: None
    }
}

/**
 * Domain model representing a scheduled reminder or recurring alert.
 */
data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String = "",
    val scheduledAt: Long,
    val repeatInterval: RepeatInterval = RepeatInterval.None,
    val isActive: Boolean = true,
    val isCompleted: Boolean = false,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
)
