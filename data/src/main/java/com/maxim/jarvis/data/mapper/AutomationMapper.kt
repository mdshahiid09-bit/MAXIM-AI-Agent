package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.core.database.entity.AutomationRoutineEntity
import com.maxim.jarvis.core.database.entity.ReminderEntity
import com.maxim.jarvis.core.database.entity.TaskHistoryEntity
import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.RepeatInterval
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import com.maxim.jarvis.domain.model.TriggerType
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable
private data class AutomationActionDto(
    val id: String = "",
    val type: String,
    val parameters: Map<String, String> = emptyMap(),
)

@Serializable
private data class TaskStepDto(
    val stepNumber: Int,
    val title: String,
    val description: String,
    val toolName: String? = null,
    val toolArguments: String? = null,
    val output: String? = null,
    val status: String = TaskStatus.Pending.storageKey,
    val durationMs: Long = 0L,
    val error: String? = null,
)

private val actionListSerializer = ListSerializer(AutomationActionDto.serializer())
private val stepListSerializer = ListSerializer(TaskStepDto.serializer())

fun AutomationRoutineEntity.toDomain(): AutomationRoutine = AutomationRoutine(
    id = id,
    name = name,
    description = description,
    isEnabled = isEnabled,
    triggerType = TriggerType.fromStorageKey(triggerType),
    triggerConfig = Converters.decodeStringMap(triggerConfig),
    actions = decodeActions(actions),
    conditions = Converters.decodeStringMap(conditions),
    lastRunAt = lastRunAt,
    runCount = runCount,
    lastError = lastError,
    createdAt = createdAt,
)

fun AutomationRoutine.toEntity(): AutomationRoutineEntity = AutomationRoutineEntity(
    id = id,
    name = name,
    description = description,
    isEnabled = isEnabled,
    triggerType = triggerType.storageKey,
    triggerConfig = Converters.encodeStringMap(triggerConfig),
    actions = encodeActions(actions),
    conditions = Converters.encodeStringMap(conditions),
    lastRunAt = lastRunAt,
    runCount = runCount,
    lastError = lastError,
    createdAt = createdAt,
)

fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = id,
    title = title,
    message = message,
    scheduledAt = scheduledAt,
    repeatInterval = RepeatInterval.fromStorageKey(repeatInterval),
    isActive = isActive,
    isCompleted = isCompleted,
    createdAt = createdAt,
)

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    title = title,
    message = message,
    scheduledAt = scheduledAt,
    repeatInterval = repeatInterval.storageKey,
    isActive = isActive,
    isCompleted = isCompleted,
    createdAt = createdAt,
)

fun TaskHistoryEntity.toDomain(): TaskResult = TaskResult(
    taskId = id,
    agentType = AgentType.fromStorageKey(agentType),
    taskDescription = taskDescription,
    status = TaskStatus.fromStorageKey(status),
    steps = decodeSteps(steps),
    summary = result,
    output = result,
    error = error,
    startedAt = startedAt,
    completedAt = completedAt,
    durationMs = duration,
)

fun TaskResult.toEntity(): TaskHistoryEntity = TaskHistoryEntity(
    id = taskId,
    agentType = agentType.storageKey,
    taskDescription = taskDescription,
    status = status.storageKey,
    steps = encodeSteps(steps),
    result = output ?: summary,
    error = error,
    startedAt = startedAt,
    completedAt = completedAt,
    duration = durationMs,
)

private fun decodeActions(rawJson: String): List<AutomationAction> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        Converters.json.decodeFromString(actionListSerializer, rawJson).map { dto ->
            AutomationAction(
                id = dto.id.ifBlank { java.util.UUID.randomUUID().toString() },
                type = dto.type,
                parameters = dto.parameters,
            )
        }
    }.getOrDefault(emptyList())
}

private fun encodeActions(actions: List<AutomationAction>): String {
    val dtos = actions.map { action ->
        AutomationActionDto(
            id = action.id,
            type = action.type,
            parameters = action.parameters,
        )
    }
    return Converters.json.encodeToString(actionListSerializer, dtos)
}

private fun decodeSteps(rawJson: String): List<TaskStep> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching {
        Converters.json.decodeFromString(stepListSerializer, rawJson).map { dto ->
            TaskStep(
                stepNumber = dto.stepNumber,
                title = dto.title,
                description = dto.description,
                toolName = dto.toolName,
                toolArguments = dto.toolArguments,
                output = dto.output,
                status = TaskStatus.fromStorageKey(dto.status),
                durationMs = dto.durationMs,
                error = dto.error,
            )
        }
    }.getOrDefault(emptyList())
}

private fun encodeSteps(steps: List<TaskStep>): String {
    val dtos = steps.map { step ->
        TaskStepDto(
            stepNumber = step.stepNumber,
            title = step.title,
            description = step.description,
            toolName = step.toolName,
            toolArguments = step.toolArguments,
            output = step.output,
            status = step.status.storageKey,
            durationMs = step.durationMs,
            error = step.error,
        )
    }
    return Converters.json.encodeToString(stepListSerializer, dtos)
}
