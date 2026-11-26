package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity storing assistant alerts and captured system notifications for triage and summaries.
 */
@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["category"]),
        Index(value = ["isRead"]),
        Index(value = ["isDismissed"]),
        Index(value = ["receivedAt"]),
        Index(value = ["packageName"]),
    ],
)
data class NotificationEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val packageName: String = "",
    val appName: String = "",
    val title: String,
    val content: String = "",
    val category: String = CATEGORY_GENERAL,
    val priority: Int = 0,
    val isRead: Boolean = false,
    val isDismissed: Boolean = false,
    val isSummarized: Boolean = false,
    val summary: String? = null,
    val actionRoute: String? = null,
    val metadataJson: String = "{}",
    val receivedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CATEGORY_GENERAL = "general"
        const val CATEGORY_ASSISTANT = "assistant"
        const val CATEGORY_SYSTEM = "system"
        const val CATEGORY_DOWNLOAD = "download"
        const val CATEGORY_UPDATE = "update"
        const val CATEGORY_REMINDER = "reminder"
        const val CATEGORY_MESSAGE = "message"
    }
}
