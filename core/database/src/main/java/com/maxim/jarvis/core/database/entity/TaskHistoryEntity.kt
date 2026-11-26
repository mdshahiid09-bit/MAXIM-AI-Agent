package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity logging autonomous agent executions, step traces, and outcomes.
 */
@Entity(
    tableName = "task_history",
    indices = [
        Index(value = ["agentType"]),
        Index(value = ["status"]),
        Index(value = ["startedAt"]),
    ],
)
data class TaskHistoryEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val agentType: String,
    val taskDescription: String,
    val status: String = STATUS_PENDING,
    val steps: String = "[]",
    val result: String? = null,
    val error: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val duration: Long = 0L,
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_RUNNING = "running"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_FAILED = "failed"
        const val STATUS_CANCELLED = "cancelled"
    }
}
