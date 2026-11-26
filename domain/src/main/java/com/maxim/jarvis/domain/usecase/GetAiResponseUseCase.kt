package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiCompletionRequest
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.repository.AiToolDefinition
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * Resolved provider and model pair chosen for an inference request.
 */
data class ResolvedModelRoute(
    val provider: AiProvider,
    val model: ModelConfig,
)

/**
 * Routes chat and agent inference requests to the optimal active [AiProvider] and [ModelConfig]
 * based on [ChatMode], [TaskType], model capabilities, user defaults, and backup fallback rules,
 * then streams response chunks back to callers.
 */
class GetAiResponseUseCase @Inject constructor(
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
    private val settingsRepository: SettingsRepository,
) {

    /**
     * Resolves the best provider/model route and streams [AiStreamChunk] events for [messages].
     */
    operator fun invoke(
        messages: List<Message>,
        systemPrompt: String = "",
        chatMode: ChatMode = ChatMode.General,
        taskTypeOverride: TaskType? = null,
        providerIdOverride: String? = null,
        modelIdOverride: String? = null,
        temperatureOverride: Float? = null,
        maxTokensOverride: Int? = null,
        streamOverride: Boolean? = null,
        tools: List<AiToolDefinition> = emptyList(),
        allowBackupFallback: Boolean = true,
    ): Flow<AiStreamChunk> = flow {
        val requiresVision = messages.any { it.attachmentPaths.isNotEmpty() }
        val requiresTools = tools.isNotEmpty()
        val settings = settingsRepository.getSettings()

        val primaryRoute = resolveModelRoute(
            chatMode = chatMode,
            taskTypeOverride = taskTypeOverride,
            providerIdOverride = providerIdOverride,
            modelIdOverride = modelIdOverride,
            requiresVision = requiresVision,
            requiresTools = requiresTools,
        )

        if (primaryRoute == null) {
            emit(
                AiStreamChunk.Error(
                    message = "No active AI provider or model is configured. Configure a provider API key in Settings.",
                    isRetryable = false,
                ),
            )
            return@flow
        }

        val streamEnabled = streamOverride
            ?: (settings.streamingEnabled && primaryRoute.model.supportsStreaming && primaryRoute.provider.supportsStreaming)

        val request = AiCompletionRequest(
            provider = primaryRoute.provider,
            model = primaryRoute.model,
            messages = messages,
            systemPrompt = systemPrompt,
            temperature = temperatureOverride ?: primaryRoute.model.temperature,
            maxTokens = maxTokensOverride ?: primaryRoute.model.maxTokens,
            topP = primaryRoute.model.topP,
            stream = streamEnabled,
            tools = tools,
        )

        val primaryOutcome = executeRoute(
            request = request,
            emitChunk = { chunk -> emit(chunk) },
        )

        if (primaryOutcome is RouteOutcome.FailedBeforeOutput && allowBackupFallback) {
            val backupRoute = resolveBackupRoute(excludingModelId = primaryRoute.model.id)
            if (backupRoute != null) {
                val backupStream = streamOverride
                    ?: (settings.streamingEnabled && backupRoute.model.supportsStreaming && backupRoute.provider.supportsStreaming)
                val backupRequest = request.copy(
                    provider = backupRoute.provider,
                    model = backupRoute.model,
                    temperature = temperatureOverride ?: backupRoute.model.temperature,
                    maxTokens = maxTokensOverride ?: backupRoute.model.maxTokens,
                    topP = backupRoute.model.topP,
                    stream = backupStream,
                )
                val backupOutcome = executeRoute(
                    request = backupRequest,
                    emitChunk = { chunk -> emit(chunk) },
                )
                if (backupOutcome is RouteOutcome.FailedBeforeOutput) {
                    emit(backupOutcome.errorChunk)
                }
                return@flow
            }
            emit(primaryOutcome.errorChunk)
        } else if (primaryOutcome is RouteOutcome.FailedBeforeOutput) {
            emit(primaryOutcome.errorChunk)
        }
    }

    /**
     * Determines the highest-priority usable [ResolvedModelRoute] for the requested parameters.
     */
    suspend fun resolveModelRoute(
        chatMode: ChatMode = ChatMode.General,
        taskTypeOverride: TaskType? = null,
        providerIdOverride: String? = null,
        modelIdOverride: String? = null,
        requiresVision: Boolean = false,
        requiresTools: Boolean = false,
    ): ResolvedModelRoute? {
        val settings = settingsRepository.getSettings()
        val activeProviders = aiProviderRepository.getAll().filter { it.isActive }
        if (activeProviders.isEmpty()) return null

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

        val targetTaskType = taskTypeOverride
            ?: if (requiresVision) TaskType.Vision else chatMode.toTaskType()

        // 1. Explicit model override
        if (!modelIdOverride.isNullOrBlank()) {
            val explicitModel = modelConfigRepository.getById(modelIdOverride)
            if (explicitModel != null && explicitModel.isActive) {
                usableProviders[explicitModel.providerId]?.let { provider ->
                    return ResolvedModelRoute(provider = provider, model = explicitModel)
                }
            }
        }

        // 2. Explicit provider override
        if (!providerIdOverride.isNullOrBlank()) {
            usableProviders[providerIdOverride]?.let { provider ->
                val providerModels = modelConfigRepository.getActiveByProvider(provider.id)
                pickBestModel(
                    candidates = providerModels,
                    preferredTaskType = targetTaskType,
                    requiresVision = requiresVision,
                    requiresTools = requiresTools,
                )?.let { model ->
                    return ResolvedModelRoute(provider = provider, model = model)
                }
            }
        }

        // 3. Vision task priority when attachments exist
        if (requiresVision) {
            val visionModel = modelConfigRepository.getForTask(TaskType.Vision)
            if (visionModel != null && visionModel.isActive && visionModel.supportsVision) {
                usableProviders[visionModel.providerId]?.let { provider ->
                    return ResolvedModelRoute(provider = provider, model = visionModel)
                }
            }
        }

        // 4. Task-specialized routing
        val specializedModel = modelConfigRepository.getForTask(targetTaskType)
        if (specializedModel != null && specializedModel.isActive &&
            (!requiresTools || specializedModel.supportsToolCalls || usableProviders[specializedModel.providerId]?.supportsToolCalls == true)
        ) {
            usableProviders[specializedModel.providerId]?.let { provider ->
                return ResolvedModelRoute(provider = provider, model = specializedModel)
            }
        }

        // 5. User settings defaults
        if (!settings.defaultModelId.isNullOrBlank()) {
            val settingsModel = modelConfigRepository.getById(settings.defaultModelId)
            if (settingsModel != null && settingsModel.isActive) {
                usableProviders[settingsModel.providerId]?.let { provider ->
                    return ResolvedModelRoute(provider = provider, model = settingsModel)
                }
            }
        }
        if (!settings.defaultProviderId.isNullOrBlank()) {
            usableProviders[settings.defaultProviderId]?.let { provider ->
                val providerModels = modelConfigRepository.getActiveByProvider(provider.id)
                pickBestModel(
                    candidates = providerModels,
                    preferredTaskType = targetTaskType,
                    requiresVision = requiresVision,
                    requiresTools = requiresTools,
                )?.let { model ->
                    return ResolvedModelRoute(provider = provider, model = model)
                }
            }
        }

        // 6. Global default model
        val globalDefault = modelConfigRepository.getDefault()
        if (globalDefault != null && globalDefault.isActive) {
            usableProviders[globalDefault.providerId]?.let { provider ->
                return ResolvedModelRoute(provider = provider, model = globalDefault)
            }
        }

        // 7. Fallback chain across General -> Fast -> Backup -> any active model
        val fallbackTasks = listOf(TaskType.General, TaskType.Fast, TaskType.Backup)
        for (fallbackTask in fallbackTasks) {
            val candidate = modelConfigRepository.getForTask(fallbackTask)
            if (candidate != null && candidate.isActive) {
                usableProviders[candidate.providerId]?.let { provider ->
                    return ResolvedModelRoute(provider = provider, model = candidate)
                }
            }
        }

        for (provider in usableProviders.values.sortedByDescending { it.isConnected }) {
            val providerModels = modelConfigRepository.getActiveByProvider(provider.id)
            pickBestModel(
                candidates = providerModels,
                preferredTaskType = targetTaskType,
                requiresVision = requiresVision,
                requiresTools = requiresTools,
            )?.let { model ->
                return ResolvedModelRoute(provider = provider, model = model)
            }
        }

        return null
    }

    private suspend fun resolveBackupRoute(excludingModelId: String): ResolvedModelRoute? {
        val backupCandidate = modelConfigRepository.getForTask(TaskType.Backup)
            ?.takeIf { it.isActive && it.id != excludingModelId }
            ?: return null

        val provider = aiProviderRepository.getById(backupCandidate.providerId)
            ?.takeIf {
                it.isActive && (!it.type.requiresApiKey || it.isConnected || it.hasApiKey || aiProviderRepository.hasApiKey(it.id))
            }
            ?: return null

        return ResolvedModelRoute(provider = provider, model = backupCandidate)
    }

    private fun pickBestModel(
        candidates: List<ModelConfig>,
        preferredTaskType: TaskType,
        requiresVision: Boolean,
        requiresTools: Boolean,
    ): ModelConfig? {
        val active = candidates.filter { it.isActive }
        if (active.isEmpty()) return null

        val capabilityFiltered = active.filter { model ->
            (!requiresVision || model.supportsVision) &&
                (!requiresTools || model.supportsToolCalls)
        }.ifEmpty { active }

        return capabilityFiltered.firstOrNull { it.taskType == preferredTaskType }
            ?: capabilityFiltered.firstOrNull { it.isDefault }
            ?: capabilityFiltered.firstOrNull()
    }

    private suspend fun executeRoute(
        request: AiCompletionRequest,
        emitChunk: suspend (AiStreamChunk) -> Unit,
    ): RouteOutcome {
        var emittedOutput = false
        var deferredFailure: AiStreamChunk.Error? = null

        try {
            if (request.stream) {
                aiProviderRepository.streamChatCompletion(request).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.ContentDelta,
                        is AiStreamChunk.ReasoningDelta,
                        is AiStreamChunk.ToolCallReceived,
                        is AiStreamChunk.Completed,
                        -> {
                            emittedOutput = true
                            emitChunk(chunk)
                        }

                        is AiStreamChunk.Started -> emitChunk(chunk)

                        is AiStreamChunk.Error -> {
                            if (emittedOutput) {
                                emitChunk(chunk)
                            } else {
                                deferredFailure = chunk
                            }
                        }
                    }
                }
            } else {
                emitChunk(AiStreamChunk.Started(request.provider.id, request.model.modelId))
                val response = aiProviderRepository.completeChat(request)
                emittedOutput = true
                if (response.content.isNotEmpty()) {
                    emitChunk(AiStreamChunk.ContentDelta(response.content))
                }
                emitChunk(
                    AiStreamChunk.Completed(
                        fullContent = response.content,
                        reasoningContent = response.reasoningContent,
                        modelUsed = response.modelUsed,
                        providerId = response.providerId,
                        promptTokens = response.promptTokens,
                        completionTokens = response.completionTokens,
                        totalTokens = response.totalTokens,
                        generationTimeMs = response.generationTimeMs,
                        toolCalls = response.toolCalls,
                        detectedEmotion = response.detectedEmotion,
                    ),
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            val errorChunk = AiStreamChunk.Error(
                message = throwable.message ?: "AI provider request failed",
                isRetryable = true,
                throwable = throwable,
            )
            if (emittedOutput) {
                emitChunk(errorChunk)
                return RouteOutcome.Succeeded
            }
            return RouteOutcome.FailedBeforeOutput(errorChunk)
        }

        return deferredFailure?.let { RouteOutcome.FailedBeforeOutput(it) } ?: RouteOutcome.Succeeded
    }

    private sealed interface RouteOutcome {
        data object Succeeded : RouteOutcome
        data class FailedBeforeOutput(val errorChunk: AiStreamChunk.Error) : RouteOutcome
    }
}
