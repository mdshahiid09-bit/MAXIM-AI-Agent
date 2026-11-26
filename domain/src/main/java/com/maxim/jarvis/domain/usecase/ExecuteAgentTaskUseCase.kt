package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiCompletionRequest
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AiToolCall
import com.maxim.jarvis.domain.repository.AiToolDefinition
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import java.util.UUID
import javax.inject.Inject

/**
 * Real-time lifecycle events emitted while planning and executing an autonomous agent task.
 */
sealed interface AgentExecutionEvent {
    data class Started(val task: TaskResult) : AgentExecutionEvent
    data class PlanningCompleted(val task: TaskResult) : AgentExecutionEvent
    data class StepStarted(val task: TaskResult, val step: TaskStep) : AgentExecutionEvent
    data class StepCompleted(val task: TaskResult, val step: TaskStep) : AgentExecutionEvent
    data class Completed(val task: TaskResult) : AgentExecutionEvent
    data class Failed(
        val task: TaskResult,
        val errorMessage: String,
        val throwable: Throwable? = null,
    ) : AgentExecutionEvent

    data class Cancelled(val task: TaskResult) : AgentExecutionEvent
}

/**
 * Callback interface supplied by runtime agent modules (such as `:core:agent`) to execute
 * domain-external tool calls like device controls, file operations, or shell commands.
 */
fun interface AgentToolExecutor {
    suspend fun execute(toolName: String, argumentsJson: String): String
}

/**
 * Plans and executes multi-step autonomous agent tasks using the configured agent LLM,
 * built-in memory/automation tools, optional external [AgentToolExecutor] handlers,
 * and persistent task history tracking.
 */
class ExecuteAgentTaskUseCase @Inject constructor(
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
    private val automationRepository: AutomationRepository,
    private val memoryRepository: MemoryRepository,
    private val searchMemoryUseCase: SearchMemoryUseCase,
    private val settingsRepository: SettingsRepository,
) {

    /**
     * Plans and executes [taskDescription] across up to [maxSteps] steps, streaming
     * [AgentExecutionEvent] progress updates and persisting task history in [AutomationRepository].
     */
    operator fun invoke(
        taskDescription: String,
        agentType: AgentType = AgentType.General,
        maxSteps: Int = DEFAULT_MAX_STEPS,
        additionalTools: List<AiToolDefinition> = emptyList(),
        toolExecutor: AgentToolExecutor? = null,
    ): Flow<AgentExecutionEvent> = flow {
        val trimmedTask = taskDescription.trim()
        val taskId = UUID.randomUUID().toString()
        val startedAt = Clock.System.now().toEpochMilliseconds()

        if (trimmedTask.isEmpty()) {
            val emptyFailure = TaskResult(
                taskId = taskId,
                agentType = agentType,
                taskDescription = taskDescription,
                status = TaskStatus.Failed,
                error = "Task description cannot be empty.",
                startedAt = startedAt,
                completedAt = startedAt,
            )
            emit(AgentExecutionEvent.Failed(emptyFailure, "Task description cannot be empty."))
            return@flow
        }

        val safeMaxSteps = maxSteps.coerceIn(1, ABSOLUTE_MAX_STEPS)
        var currentTask = TaskResult(
            taskId = taskId,
            agentType = agentType,
            taskDescription = trimmedTask,
            status = TaskStatus.Running,
            startedAt = startedAt,
        )
        automationRepository.saveTaskResult(currentTask)
        emit(AgentExecutionEvent.Started(currentTask))

        try {
            val route = resolveAgentRoute()
            if (route == null) {
                val now = Clock.System.now().toEpochMilliseconds()
                currentTask = currentTask.copy(
                    status = TaskStatus.Failed,
                    error = "No active AI provider or model configured for agent execution.",
                    completedAt = now,
                    durationMs = (now - startedAt).coerceAtLeast(0L),
                )
                automationRepository.updateTaskResult(currentTask)
                emit(AgentExecutionEvent.Failed(currentTask, currentTask.error.orEmpty()))
                return@flow
            }

            val settings = settingsRepository.getSettings()
            val memoryContext = if (settings.memoryEnabled) {
                searchMemoryUseCase.formatContextBlock(query = trimmedTask, limit = 8)
            } else {
                ""
            }

            // Phase 1: Plan structured steps
            val plannedSteps = generatePlan(
                provider = route.first,
                model = route.second,
                taskId = taskId,
                taskDescription = trimmedTask,
                agentType = agentType,
                memoryContext = memoryContext,
                maxSteps = safeMaxSteps,
            )
            currentTask = currentTask.copy(steps = plannedSteps)
            automationRepository.updateTaskResult(currentTask)
            emit(AgentExecutionEvent.PlanningCompleted(currentTask))

            // Phase 2: Execute each step sequentially with tool support
            val tools = (builtInTools() + additionalTools).distinctBy { it.name }
            val stepOutputs = mutableListOf<String>()
            val mutableSteps = plannedSteps.toMutableList()

            for (index in mutableSteps.indices) {
                val stepStart = Clock.System.now().toEpochMilliseconds()
                val runningStep = mutableSteps[index].copy(status = TaskStatus.Running)
                mutableSteps[index] = runningStep
                currentTask = currentTask.copy(steps = mutableSteps.toList())
                automationRepository.updateTaskResult(currentTask)
                emit(AgentExecutionEvent.StepStarted(currentTask, runningStep))

                val stepResult = executeStep(
                    provider = route.first,
                    model = route.second,
                    taskId = taskId,
                    taskDescription = trimmedTask,
                    agentType = agentType,
                    step = runningStep,
                    priorOutputs = stepOutputs,
                    memoryContext = memoryContext,
                    tools = tools,
                    toolExecutor = toolExecutor,
                )

                val stepEnd = Clock.System.now().toEpochMilliseconds()
                val completedStep = runningStep.copy(
                    toolName = stepResult.lastToolName ?: runningStep.toolName,
                    toolArguments = stepResult.lastToolArgs ?: runningStep.toolArguments,
                    output = stepResult.output,
                    status = TaskStatus.Completed,
                    durationMs = (stepEnd - stepStart).coerceAtLeast(0L),
                )
                mutableSteps[index] = completedStep
                stepOutputs += "Step ${completedStep.stepNumber} (${completedStep.title}): ${completedStep.output.orEmpty()}"

                currentTask = currentTask.copy(steps = mutableSteps.toList())
                automationRepository.updateTaskResult(currentTask)
                emit(AgentExecutionEvent.StepCompleted(currentTask, completedStep))
            }

            // Phase 3: Synthesize final outcome
            val finalOutput = synthesizeFinalOutput(
                provider = route.first,
                model = route.second,
                taskId = taskId,
                taskDescription = trimmedTask,
                stepOutputs = stepOutputs,
            )

            val completedAt = Clock.System.now().toEpochMilliseconds()
            currentTask = currentTask.copy(
                status = TaskStatus.Completed,
                summary = finalOutput.lines().firstOrNull { it.isNotBlank() }?.take(200) ?: finalOutput.take(200),
                output = finalOutput,
                completedAt = completedAt,
                durationMs = (completedAt - startedAt).coerceAtLeast(0L),
            )
            automationRepository.updateTaskResult(currentTask)
            emit(AgentExecutionEvent.Completed(currentTask))
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                val cancelledAt = Clock.System.now().toEpochMilliseconds()
                val updatedSteps = currentTask.steps.map { step ->
                    if (step.status == TaskStatus.Running) step.copy(status = TaskStatus.Cancelled) else step
                }
                currentTask = currentTask.copy(
                    status = TaskStatus.Cancelled,
                    steps = updatedSteps,
                    error = "Task cancelled",
                    completedAt = cancelledAt,
                    durationMs = (cancelledAt - startedAt).coerceAtLeast(0L),
                )
                automationRepository.updateTaskResult(currentTask)
            }
            throw cancellation
        } catch (throwable: Throwable) {
            val failedAt = Clock.System.now().toEpochMilliseconds()
            val errorMsg = throwable.message ?: "Agent task execution failed"
            val updatedSteps = currentTask.steps.map { step ->
                if (step.status == TaskStatus.Running) {
                    step.copy(status = TaskStatus.Failed, error = errorMsg)
                } else {
                    step
                }
            }
            currentTask = currentTask.copy(
                status = TaskStatus.Failed,
                steps = updatedSteps,
                error = errorMsg,
                completedAt = failedAt,
                durationMs = (failedAt - startedAt).coerceAtLeast(0L),
            )
            automationRepository.updateTaskResult(currentTask)
            emit(AgentExecutionEvent.Failed(currentTask, errorMsg, throwable))
        }
    }

    private suspend fun resolveAgentRoute(): Pair<AiProvider, ModelConfig>? {
        val activeProviders = aiProviderRepository.getAll().filter { it.isActive }
        val usableProviders = mutableMapOf<String, AiProvider>()
        for (provider in activeProviders) {
            val hasCredentials = !provider.type.requiresApiKey ||
                provider.isConnected ||
                provider.hasApiKey ||
                aiProviderRepository.hasApiKey(provider.id)
            if (hasCredentials) {
                usableProviders[provider.id] = provider
            }
        }
        if (usableProviders.isEmpty()) return null

        val taskPriority = listOf(
            TaskType.Agent,
            TaskType.Reasoning,
            TaskType.General,
            TaskType.Backup,
        )
        for (taskType in taskPriority) {
            val model = modelConfigRepository.getForTask(taskType)
            if (model != null && model.isActive) {
                usableProviders[model.providerId]?.let { return it to model }
            }
        }

        val defaultModel = modelConfigRepository.getDefault()
        if (defaultModel != null && defaultModel.isActive) {
            usableProviders[defaultModel.providerId]?.let { return it to defaultModel }
        }

        for (provider in usableProviders.values) {
            val firstModel = modelConfigRepository.getActiveByProvider(provider.id).firstOrNull()
            if (firstModel != null) return provider to firstModel
        }
        return null
    }

    private suspend fun generatePlan(
        provider: AiProvider,
        model: ModelConfig,
        taskId: String,
        taskDescription: String,
        agentType: AgentType,
        memoryContext: String,
        maxSteps: Int,
    ): List<TaskStep> {
        val planningPrompt = buildString {
            appendLine("Create a concise, actionable numbered plan of at most $maxSteps steps to accomplish:")
            appendLine(taskDescription)
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext)
            }
            appendLine()
            appendLine("Respond ONLY with numbered lines in the format: `1. Step Title: concise action description`.")
        }

        val response = aiProviderRepository.completeChat(
            AiCompletionRequest(
                provider = provider,
                model = model,
                messages = listOf(
                    Message(
                        conversationId = taskId,
                        role = Role.User,
                        content = planningPrompt,
                    ),
                ),
                systemPrompt = "You are MAXIM's ${agentType.displayName}. Break tasks into clear, minimal, verifiable steps.",
                stream = false,
            ),
        )

        return parsePlanSteps(response.content, taskDescription, maxSteps)
    }

    internal fun parsePlanSteps(
        planText: String,
        fallbackDescription: String,
        maxSteps: Int,
    ): List<TaskStep> {
        val parsed = planText
            .lines()
            .map { it.trim() }
            .filter { STEP_LINE_REGEX.containsMatchIn(it) }
            .take(maxSteps)
            .mapIndexed { index, line ->
                val body = line.replaceFirst(STEP_LINE_REGEX, "").trim()
                val colonIndex = body.indexOf(':')
                val title = if (colonIndex in 1..60) {
                    body.substring(0, colonIndex).trim()
                } else {
                    body.take(50).trim().ifEmpty { "Step ${index + 1}" }
                }
                val description = if (colonIndex in 1..60 && colonIndex < body.lastIndex) {
                    body.substring(colonIndex + 1).trim()
                } else {
                    body.ifEmpty { fallbackDescription }
                }
                TaskStep(
                    stepNumber = index + 1,
                    title = title,
                    description = description,
                    status = TaskStatus.Pending,
                )
            }

        return parsed.ifEmpty {
            listOf(
                TaskStep(
                    stepNumber = 1,
                    title = "Execute Task",
                    description = fallbackDescription,
                    status = TaskStatus.Pending,
                ),
            )
        }
    }

    private suspend fun executeStep(
        provider: AiProvider,
        model: ModelConfig,
        taskId: String,
        taskDescription: String,
        agentType: AgentType,
        step: TaskStep,
        priorOutputs: List<String>,
        memoryContext: String,
        tools: List<AiToolDefinition>,
        toolExecutor: AgentToolExecutor?,
    ): StepExecutionResult {
        val stepPrompt = buildString {
            appendLine("Overall Goal: $taskDescription")
            appendLine("Current Step ${step.stepNumber}: ${step.title} — ${step.description}")
            if (priorOutputs.isNotEmpty()) {
                appendLine()
                appendLine("Completed Step Outputs:")
                priorOutputs.forEach { appendLine("- $it") }
            }
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext)
            }
            appendLine()
            appendLine("Execute this step and provide the concrete result or invoke a tool if needed.")
        }

        val conversation = mutableListOf(
            Message(
                conversationId = taskId,
                role = Role.User,
                content = stepPrompt,
            ),
        )

        val supportsTools = model.supportsToolCalls || provider.supportsToolCalls
        var response = aiProviderRepository.completeChat(
            AiCompletionRequest(
                provider = provider,
                model = model,
                messages = conversation,
                systemPrompt = "You are MAXIM's ${agentType.displayName}. Execute the current step accurately.",
                stream = false,
                tools = if (supportsTools) tools else emptyList(),
            ),
        )

        var lastToolName: String? = null
        var lastToolArgs: String? = null

        var rounds = 0
        while (response.toolCalls.isNotEmpty() && rounds < MAX_TOOL_ROUNDS_PER_STEP) {
            rounds++
            for (toolCall in response.toolCalls) {
                lastToolName = toolCall.name
                lastToolArgs = toolCall.argumentsJson
                val toolOutput = dispatchToolCall(toolCall, toolExecutor)
                conversation += Message(
                    conversationId = taskId,
                    role = Role.Tool,
                    content = toolOutput,
                    toolCallName = toolCall.name,
                    toolCallArgs = toolCall.argumentsJson,
                )
            }

            response = aiProviderRepository.completeChat(
                AiCompletionRequest(
                    provider = provider,
                    model = model,
                    messages = conversation,
                    systemPrompt = "You are MAXIM's ${agentType.displayName}. Summarize the step outcome using the tool outputs.",
                    stream = false,
                    tools = emptyList(),
                ),
            )
        }

        return StepExecutionResult(
            output = response.content.trim(),
            lastToolName = lastToolName,
            lastToolArgs = lastToolArgs,
        )
    }

    private suspend fun dispatchToolCall(
        toolCall: AiToolCall,
        externalExecutor: AgentToolExecutor?,
    ): String = when (toolCall.name) {
        TOOL_SEARCH_MEMORY -> {
            val query = extractJsonStringValue(toolCall.argumentsJson, "query")
                ?: toolCall.argumentsJson
            val found = searchMemoryUseCase(query = query, limit = 6)
            if (found.isEmpty()) {
                "No relevant memories found for '$query'."
            } else {
                found.joinToString("\n") { "- [${it.category.storageKey}] ${it.content}" }
            }
        }

        TOOL_SAVE_MEMORY -> {
            val content = extractJsonStringValue(toolCall.argumentsJson, "content").orEmpty()
            if (content.isBlank()) {
                "Error: missing 'content' field for save_memory."
            } else {
                val category = MemoryCategory.fromStorageKey(
                    extractJsonStringValue(toolCall.argumentsJson, "category"),
                )
                val memory = Memory(
                    category = category,
                    content = content,
                    source = MemorySource.System,
                    importance = 6,
                )
                memoryRepository.insert(memory)
                "Saved memory (${memory.id}): $content"
            }
        }

        TOOL_CREATE_REMINDER -> {
            val title = extractJsonStringValue(toolCall.argumentsJson, "title").orEmpty()
            val message = extractJsonStringValue(toolCall.argumentsJson, "message").orEmpty()
            val delayMinutes = extractJsonStringValue(toolCall.argumentsJson, "delayMinutes")
                ?.toLongOrNull()
                ?.coerceAtLeast(1L)
                ?: 30L
            if (title.isBlank()) {
                "Error: missing 'title' field for create_reminder."
            } else {
                val scheduledAt = Clock.System.now().toEpochMilliseconds() + delayMinutes * 60_000L
                val reminder = Reminder(
                    title = title,
                    message = message,
                    scheduledAt = scheduledAt,
                )
                automationRepository.saveReminder(reminder)
                "Scheduled reminder '$title' (${reminder.id}) in $delayMinutes minutes."
            }
        }

        TOOL_LIST_ROUTINES -> {
            val routines = automationRepository.getEnabledByTriggerType(
                com.maxim.jarvis.domain.model.TriggerType.Command,
            )
            if (routines.isEmpty()) {
                "No enabled command routines found."
            } else {
                routines.joinToString("\n") { "- ${it.name}: ${it.description}" }
            }
        }

        else -> {
            if (externalExecutor != null) {
                externalExecutor.execute(toolCall.name, toolCall.argumentsJson)
            } else {
                "Tool '${toolCall.name}' is not registered in this environment."
            }
        }
    }

    private suspend fun synthesizeFinalOutput(
        provider: AiProvider,
        model: ModelConfig,
        taskId: String,
        taskDescription: String,
        stepOutputs: List<String>,
    ): String {
        if (stepOutputs.size == 1) {
            return stepOutputs.first().substringAfter(": ").trim()
        }

        val prompt = buildString {
            appendLine("Task: $taskDescription")
            appendLine()
            appendLine("Step Results:")
            stepOutputs.forEach { appendLine("- $it") }
            appendLine()
            appendLine("Synthesize a clear, concise final result for the user.")
        }

        val response = aiProviderRepository.completeChat(
            AiCompletionRequest(
                provider = provider,
                model = model,
                messages = listOf(
                    Message(
                        conversationId = taskId,
                        role = Role.User,
                        content = prompt,
                    ),
                ),
                systemPrompt = "You are MAXIM. Provide a clear, direct summary of the completed task.",
                stream = false,
            ),
        )
        return response.content.trim().ifEmpty { stepOutputs.joinToString("\n") }
    }

    private fun extractJsonStringValue(json: String, key: String): String? {
        val stringMatch = Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(json)
        if (stringMatch != null) return stringMatch.groupValues[1]
        val primitiveMatch = Regex("\"$key\"\\s*:\\s*([0-9]+)").find(json)
        return primitiveMatch?.groupValues?.get(1)
    }

    private fun builtInTools(): List<AiToolDefinition> = listOf(
        AiToolDefinition(
            name = TOOL_SEARCH_MEMORY,
            description = "Search long-term user memories and preferences.",
            parametersSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
        ),
        AiToolDefinition(
            name = TOOL_SAVE_MEMORY,
            description = "Persist an important user preference or fact to long-term memory.",
            parametersSchemaJson = """{"type":"object","properties":{"content":{"type":"string"},"category":{"type":"string"}},"required":["content"]}""",
        ),
        AiToolDefinition(
            name = TOOL_CREATE_REMINDER,
            description = "Schedule a reminder notification for the user.",
            parametersSchemaJson = """{"type":"object","properties":{"title":{"type":"string"},"message":{"type":"string"},"delayMinutes":{"type":"integer"}},"required":["title"]}""",
        ),
        AiToolDefinition(
            name = TOOL_LIST_ROUTINES,
            description = "List enabled command-triggered automation routines.",
            parametersSchemaJson = """{"type":"object","properties":{}}""",
        ),
    )

    private data class StepExecutionResult(
        val output: String,
        val lastToolName: String?,
        val lastToolArgs: String?,
    )

    companion object {
        const val DEFAULT_MAX_STEPS = 5
        private const val ABSOLUTE_MAX_STEPS = 12
        private const val MAX_TOOL_ROUNDS_PER_STEP = 3

        private const val TOOL_SEARCH_MEMORY = "search_memory"
        private const val TOOL_SAVE_MEMORY = "save_memory"
        private const val TOOL_CREATE_REMINDER = "create_reminder"
        private const val TOOL_LIST_ROUTINES = "list_routines"

        private val STEP_LINE_REGEX = Regex("^(\\d+[.)]|[-*])\\s+")
    }
}
