package com.maxim.jarvis.feature.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * UI state for the AI Providers & Task Routing screen.
 */
data class ProvidersUiState(
    val isLoading: Boolean = true,
    val providers: List<AiProvider> = emptyList(),
    val models: List<ModelConfig> = emptyList(),
    val taskAssignments: Map<TaskType, ModelConfig?> = emptyMap(),
    val snackbarMessage: String? = null,
)

/**
 * ViewModel managing all 10 AI provider types, custom OpenAI-compatible provider creation,
 * and capability-checked [TaskType] routing.
 */
@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProvidersUiState())
    val uiState: StateFlow<ProvidersUiState> = _uiState.asStateFlow()

    init {
        ensureDefaultProvidersSeeded()
        observeProvidersAndModels()
    }

    private fun ensureDefaultProvidersSeeded() {
        viewModelScope.launch {
            val existing = aiProviderRepository.getAll()
            val existingTypes = existing.map { it.type }.toSet()
            val missing = ProviderType.entries
                .filterNot { it in existingTypes }
                .map { type ->
                    AiProvider(
                        id = "provider_${type.storageKey}",
                        name = type.displayName,
                        type = type,
                        baseUrl = type.defaultBaseUrl,
                        isActive = type != ProviderType.Custom,
                        supportsStreaming = true,
                        supportsToolCalls = type != ProviderType.Custom,
                        supportsVision = type in setOf(
                            ProviderType.OpenRouter,
                            ProviderType.Gemini,
                            ProviderType.OpenAI,
                            ProviderType.Anthropic,
                        ),
                    )
                }
            if (missing.isNotEmpty()) {
                aiProviderRepository.insertAll(missing)
            }
            val geminiProvider = (existing + missing).firstOrNull { it.type == ProviderType.Gemini }
            if (geminiProvider != null) {
                val existingGeminiModels = modelConfigRepository.getActiveByProvider(geminiProvider.id)
                val existingIds = existingGeminiModels.map { it.modelId }.toSet()
                val liveDefaults = listOf(
                    ModelConfig(
                        id = "${geminiProvider.id}_gemini-3.8-live",
                        providerId = geminiProvider.id,
                        modelId = "gemini-3.8-live",
                        displayName = "Gemini 3.8 Live (Audio & Bidi)",
                        taskType = TaskType.Fast,
                        contextLength = 1_048_576,
                        maxOutputTokens = 8_192,
                        supportsStreaming = true,
                        supportsToolCalls = true,
                        supportsVision = true,
                    ),
                    ModelConfig(
                        id = "${geminiProvider.id}_gemini-3.8-live-extended-thinking",
                        providerId = geminiProvider.id,
                        modelId = "gemini-3.8-live-extended-thinking",
                        displayName = "Gemini 3.8 Live Extended Thinking",
                        taskType = TaskType.Reasoning,
                        contextLength = 1_048_576,
                        maxOutputTokens = 16_384,
                        supportsStreaming = true,
                        supportsToolCalls = true,
                        supportsVision = true,
                    ),
                ).filterNot { it.modelId in existingIds }
                if (liveDefaults.isNotEmpty()) {
                    modelConfigRepository.insertAll(liveDefaults)
                }
            }
        }
    }

    private fun observeProvidersAndModels() {
        viewModelScope.launch {
            combine(
                aiProviderRepository.observeAll(),
                modelConfigRepository.observeAll(),
            ) { providers, models ->
                val sortedProviders = providers.sortedBy { it.type.ordinal }
                val assignments = TaskType.entries.associateWith { task ->
                    models.firstOrNull { it.taskType == task && it.isActive }
                        ?: models.firstOrNull { it.taskType == task }
                }
                Triple(sortedProviders, models, assignments)
            }.collect { (providers, models, assignments) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        providers = providers,
                        models = models,
                        taskAssignments = assignments,
                    )
                }
            }
        }
    }

    fun addCustomProvider(
        name: String,
        baseUrl: String,
        apiKey: String,
        supportsStreaming: Boolean,
        supportsToolCalls: Boolean,
        supportsVision: Boolean,
    ) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { "Custom OpenAI-Compatible" }
            val cleanUrl = baseUrl.trim().removeSuffix("/")
            if (cleanUrl.isBlank()) {
                showSnackbar("Base URL is required for custom provider")
                return@launch
            }
            val id = "custom_${UUID.randomUUID()}"
            val provider = AiProvider(
                id = id,
                name = cleanName,
                type = ProviderType.Custom,
                baseUrl = cleanUrl,
                isActive = true,
                hasApiKey = apiKey.isNotBlank(),
                supportsStreaming = supportsStreaming,
                supportsToolCalls = supportsToolCalls,
                supportsVision = supportsVision,
            )
            aiProviderRepository.insert(provider)
            if (apiKey.isNotBlank()) {
                aiProviderRepository.setApiKey(id, apiKey.trim())
            }
            showSnackbar("Added custom provider \"$cleanName\"")
        }
    }

    fun assignModelToTask(taskType: TaskType, model: ModelConfig) {
        viewModelScope.launch {
            val provider = _uiState.value.providers.firstOrNull { it.id == model.providerId }
            when (val compatibility = ProviderRoutingPolicy.validateAssignment(taskType, model, provider)) {
                is RoutingCompatibility.Incompatible -> {
                    showSnackbar(compatibility.reason)
                }

                is RoutingCompatibility.Warning -> {
                    modelConfigRepository.update(model.copy(taskType = taskType, isActive = true))
                    showSnackbar("Assigned with note: ${compatibility.reason}")
                }

                RoutingCompatibility.Compatible -> {
                    modelConfigRepository.update(model.copy(taskType = taskType, isActive = true))
                    showSnackbar("${model.displayName} assigned to ${taskType.displayName}")
                }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }
}
