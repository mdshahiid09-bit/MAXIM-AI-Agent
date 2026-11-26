package com.maxim.jarvis.feature.providers

import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType

/**
 * Result of validating whether a [ModelConfig] (and its parent [AiProvider]) satisfies
 * the capability requirements for a [TaskType].
 */
sealed interface RoutingCompatibility {
    data object Compatible : RoutingCompatibility
    data class Warning(val reason: String) : RoutingCompatibility
    data class Incompatible(val reason: String) : RoutingCompatibility
}

/**
 * Pure capability validation and task-routing policy for MAXIM's 8 [TaskType] slots.
 */
object ProviderRoutingPolicy {

    /**
     * Evaluates whether [model] (hosted by [provider]) can be assigned to [taskType].
     */
    fun validateAssignment(
        taskType: TaskType,
        model: ModelConfig,
        provider: AiProvider? = null,
    ): RoutingCompatibility {
        val effectiveVision = model.supportsVision || (provider?.supportsVision == true)
        val effectiveTools = model.supportsToolCalls || (provider?.supportsToolCalls == true)
        val effectiveStreaming = model.supportsStreaming && (provider?.supportsStreaming ?: true)

        return when (taskType) {
            TaskType.Vision -> {
                if (!effectiveVision) {
                    RoutingCompatibility.Incompatible(
                        "${model.displayName} does not support Vision inputs.",
                    )
                } else {
                    RoutingCompatibility.Compatible
                }
            }

            TaskType.Agent -> {
                if (!effectiveTools) {
                    RoutingCompatibility.Incompatible(
                        "${model.displayName} does not support tool/function calls required for Agent execution.",
                    )
                } else {
                    RoutingCompatibility.Compatible
                }
            }

            TaskType.Coding,
            TaskType.Research,
            -> {
                if (!effectiveTools) {
                    RoutingCompatibility.Warning(
                        "${model.displayName} lacks native tool-calling; multi-step tool use may be limited.",
                    )
                } else {
                    RoutingCompatibility.Compatible
                }
            }

            TaskType.Fast -> {
                if (!effectiveStreaming) {
                    RoutingCompatibility.Warning(
                        "${model.displayName} does not support streaming; responses will arrive in a single batch.",
                    )
                } else {
                    RoutingCompatibility.Compatible
                }
            }

            TaskType.General,
            TaskType.Reasoning,
            TaskType.Backup,
            -> RoutingCompatibility.Compatible
        }
    }

    /**
     * Filters [models] to those that are not [RoutingCompatibility.Incompatible] for [taskType].
     */
    fun eligibleModelsForTask(
        taskType: TaskType,
        models: List<ModelConfig>,
        providersById: Map<String, AiProvider> = emptyMap(),
    ): List<ModelConfig> = models.filter { model ->
        val provider = providersById[model.providerId]
        validateAssignment(taskType, model, provider) !is RoutingCompatibility.Incompatible
    }
}
