package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing a scheduled reminder or recurring alarm alert.
 */
@Entity(
    tableName = "reminders",
    indices = [
        Index(value = ["scheduledAt"]),
        Index(value = ["isActive"]),
        Index(value = ["isCompleted"]),
    ],
)
data class ReminderEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String = "",
    val scheduledAt: Long,
    val repeatInterval: String? = null,
    val isActive: Boolean = true,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val REPEAT_NONE = "none"
        const val REPEAT_HOURLY = "hourly"
        const val REPEAT_DAILY = "daily"
        const val REPEAT_WEEKLY = "weekly"
        const val REPEAT_MONTHLY = "monthly"
    }
}
