package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Execution lifecycle state for an autonomous agent task or individual plan step.
 */
enum class TaskStatus(val storageKey: String) {
    Pending("pending"),
    Running("running"),
    Completed("completed"),
    Failed("failed"),
    Cancelled("cancelled");

    val isTerminal: Boolean
        get() = this == Completed || this == Failed || this == Cancelled

    companion object {
        fun fromStorageKey(key: String?): TaskStatus =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Pending
    }
}

/**
 * Specialized autonomous agent persona/capability domain.
 */
enum class AgentType(
    val storageKey: String,
    val displayName: String,
) {
    General("general", "General Agent"),
    Research("research", "Research Agent"),
    Coding("coding", "Coding Agent"),
    Automation("automation", "Automation Agent"),
    DeviceControl("device_control", "Device Control Agent"),
    FileManager("file_manager", "File Manager Agent"),
    Terminal("terminal", "Terminal Agent");

    companion object {
        fun fromStorageKey(key: String?): AgentType =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: General
    }
}

/**
 * Single planned and executed step within an agent task run.
 */
data class TaskStep(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val toolName: String? = null,
    val toolArguments: String? = null,
    val output: String? = null,
    val status: TaskStatus = TaskStatus.Pending,
    val durationMs: Long = 0L,
    val error: String? = null,
)

/**
 * Domain model capturing the execution plan, step traces, and final result of an agent task.
 */
data class TaskResult(
    val taskId: String = UUID.randomUUID().toString(),
    val agentType: AgentType = AgentType.General,
    val taskDescription: String,
    val status: TaskStatus = TaskStatus.Pending,
    val steps: List<TaskStep> = emptyList(),
    val summary: String? = null,
    val output: String? = null,
    val artifacts: List<String> = emptyList(),
    val error: String? = null,
    val startedAt: Long = Clock.System.now().toEpochMilliseconds(),
    val completedAt: Long? = null,
    val durationMs: Long = 0L,
) {
    val isSuccess: Boolean
        get() = status == TaskStatus.Completed && error == null
}
