package com.maxim.jarvis.core.agent

import com.maxim.jarvis.core.agent.accessibility.AccessibilityController
import com.maxim.jarvis.core.agent.persona.EmotionEngine
import com.maxim.jarvis.core.agent.persona.PersonaManager
import com.maxim.jarvis.core.agent.tool.ToolRegistry
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.usecase.AgentExecutionEvent
import com.maxim.jarvis.domain.usecase.AgentToolExecutor
import com.maxim.jarvis.domain.usecase.ExecuteAgentTaskUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Explicit cognitive execution phases of MAXIM's autonomous agent loop:
 * `OBSERVE → UNDERSTAND → THINK → PLAN → SELECT_TOOLS → EXECUTE → VERIFY → RESPOND`.
 */
enum class AgentPhase {
    IDLE,
    OBSERVE,
    UNDERSTAND,
    THINK,
    PLAN,
    SELECT_TOOLS,
    EXECUTE,
    VERIFY,
    RESPOND,
}

/**
 * Pending user-confirmation prompt for [ToolRiskLevel.HIGH] or [ToolRiskLevel.CRITICAL] tools.
 */
data class ToolConfirmationRequest(
    val requestId: String,
    val toolName: String,
    val argumentsJson: String,
    val riskLevel: ToolRiskLevel,
    val description: String,
)

/**
 * Coordinates the end-to-end autonomous agent pipeline:
 * `OBSERVE → UNDERSTAND → THINK → PLAN → SELECT TOOLS → EXECUTE → VERIFY → RESPOND`,
 * with [Job] cancellation, high-risk tool confirmation gating, execution verification,
 * and persistent task history via [AutomationRepository].
 */
@Singleton
class AgentOrchestrator @Inject constructor(
    private val planner: AgentPlanner,
    private val toolRegistry: ToolRegistry,
    private val executeAgentTaskUseCase: ExecuteAgentTaskUseCase,
    private val automationRepository: AutomationRepository,
    private val personaManager: PersonaManager,
    private val emotionEngine: EmotionEngine,
    private val accessibilityController: AccessibilityController,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _currentPhase = MutableStateFlow(AgentPhase.IDLE)
    val currentPhase: StateFlow<AgentPhase> = _currentPhase.asStateFlow()

    private val _currentTask = MutableStateFlow<TaskResult?>(null)
    val currentTask: StateFlow<TaskResult?> = _currentTask.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ToolConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ToolConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    private var activeJob: Job? = null
    private var pendingDeferred: CompletableDeferred<Boolean>? = null

    /**
     * Launches an autonomous agent task for [taskDescription]. Cancels any prior running job.
     */
    fun runTask(
        taskDescription: String,
        maxSteps: Int = ExecuteAgentTaskUseCase.DEFAULT_MAX_STEPS,
    ): Job {
        cancelCurrentTask()

        val job = scope.launch {
            _currentPhase.value = AgentPhase.OBSERVE
            val screenContext = accessibilityController.screenSummary.value
            val observedGoal = if (!screenContext.isNullOrBlank()) {
                "$taskDescription\n[Active Screen Context: $screenContext]"
            } else {
                taskDescription
            }

            _currentPhase.value = AgentPhase.UNDERSTAND
            val emotionState = emotionEngine.analyzeContext(taskDescription)
            Timber.d(
                "Agent understood goal with persona=%s emotion=%s",
                personaManager.activePersona.value.displayName,
                emotionState.emotion.name,
            )

            _currentPhase.value = AgentPhase.THINK
            val plan = planner.buildPlan(goal = observedGoal, maxSteps = maxSteps)

            _currentPhase.value = AgentPhase.PLAN
            _currentPhase.value = AgentPhase.SELECT_TOOLS
            val toolDefinitions = plan.candidateTools.map { it.toAiToolDefinition() }

            val gatedExecutor = AgentToolExecutor { toolName, argumentsJson ->
                executeWithConfirmationAndVerification(toolName, argumentsJson)
            }

            _currentPhase.value = AgentPhase.EXECUTE
            executeAgentTaskUseCase(
                taskDescription = observedGoal,
                agentType = plan.agentType,
                maxSteps = maxSteps,
                additionalTools = toolDefinitions,
                toolExecutor = gatedExecutor,
            ).collect { event ->
                when (event) {
                    is AgentExecutionEvent.Started -> {
                        _currentTask.value = event.task
                        automationRepository.saveTaskResult(event.task)
                    }
                    is AgentExecutionEvent.PlanningCompleted -> {
                        _currentPhase.value = AgentPhase.EXECUTE
                        _currentTask.value = event.task
                        automationRepository.updateTaskResult(event.task)
                    }
                    is AgentExecutionEvent.StepStarted -> {
                        _currentPhase.value = AgentPhase.EXECUTE
                        _currentTask.value = event.task
                    }
                    is AgentExecutionEvent.StepCompleted -> {
                        _currentPhase.value = AgentPhase.VERIFY
                        _currentTask.value = event.task
                        automationRepository.updateTaskResult(event.task)
                    }
                    is AgentExecutionEvent.Completed -> {
                        _currentPhase.value = AgentPhase.RESPOND
                        val verifiedTask = verifyCompletedTask(event.task)
                        _currentTask.value = verifiedTask
                        automationRepository.saveTaskResult(verifiedTask)
                        _currentPhase.value = AgentPhase.IDLE
                    }
                    is AgentExecutionEvent.Failed -> {
                        _currentTask.value = event.task
                        automationRepository.saveTaskResult(event.task)
                        _currentPhase.value = AgentPhase.IDLE
                    }
                    is AgentExecutionEvent.Cancelled -> {
                        _currentTask.value = event.task
                        automationRepository.saveTaskResult(event.task)
                        _currentPhase.value = AgentPhase.IDLE
                    }
                }
            }
        }

        activeJob = job
        return job
    }

    /**
     * Resolves a pending [ToolConfirmationRequest] with [approved].
     */
    fun respondToConfirmation(requestId: String, approved: Boolean) {
        val current = _pendingConfirmation.value
        if (current?.requestId == requestId) {
            _pendingConfirmation.value = null
            pendingDeferred?.complete(approved)
            pendingDeferred = null
        }
    }

    /**
     * Cancels the active agent [Job] and rejects any pending tool confirmation.
     */
    fun cancelCurrentTask() {
        pendingDeferred?.complete(false)
        pendingDeferred = null
        _pendingConfirmation.value = null
        activeJob?.cancel()
        activeJob = null
        _currentPhase.value = AgentPhase.IDLE
    }

    private suspend fun executeWithConfirmationAndVerification(
        toolName: String,
        argumentsJson: String,
    ): String {
        val tool = toolRegistry.getTool(toolName)
            ?: return "Tool '$toolName' is not registered."

        if (tool.riskLevel == ToolRiskLevel.HIGH || tool.riskLevel == ToolRiskLevel.CRITICAL) {
            val request = ToolConfirmationRequest(
                requestId = UUID.randomUUID().toString(),
                toolName = tool.name,
                argumentsJson = argumentsJson,
                riskLevel = tool.riskLevel,
                description = tool.description,
            )
            val deferred = CompletableDeferred<Boolean>()
            pendingDeferred = deferred
            _pendingConfirmation.value = request

            val approved = try {
                deferred.await()
            } finally {
                if (_pendingConfirmation.value?.requestId == request.requestId) {
                    _pendingConfirmation.value = null
                }
            }

            if (!approved) {
                return "Execution of '${tool.name}' was declined by user confirmation gate."
            }
        }

        val result = toolRegistry.executeTool(toolName, argumentsJson)
        _currentPhase.value = AgentPhase.VERIFY
        return if (result.success) {
            result.output
        } else {
            "Tool '${tool.name}' failed: ${result.error ?: result.output}"
        }
    }

    internal fun verifyCompletedTask(task: TaskResult): TaskResult {
        val hasFailedStep = task.steps.any { it.status == TaskStatus.Failed }
        return if (hasFailedStep && task.status == TaskStatus.Completed) {
            task.copy(
                status = TaskStatus.Failed,
                error = "One or more agent steps failed during verification.",
            )
        } else {
            task
        }
    }
}
