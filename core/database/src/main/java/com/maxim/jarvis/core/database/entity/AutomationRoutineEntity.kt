package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing an automated routine with triggers, conditions, and action pipelines.
 */
@Entity(
    tableName = "automation_routines",
    indices = [
        Index(value = ["isEnabled"]),
        Index(value = ["triggerType"]),
        Index(value = ["createdAt"]),
    ],
)
data class AutomationRoutineEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val isEnabled: Boolean = true,
    val triggerType: String,
    val triggerConfig: String = "{}",
    val actions: String = "[]",
    val conditions: String = "{}",
    val lastRunAt: Long? = null,
    val runCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val TRIGGER_TIME = "time"
        const val TRIGGER_COMMAND = "command"
        const val TRIGGER_EVENT = "event"
    }
}
