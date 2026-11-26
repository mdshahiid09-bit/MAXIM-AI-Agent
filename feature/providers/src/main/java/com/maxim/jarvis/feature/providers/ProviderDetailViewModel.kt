package com.maxim.jarvis.feature.providers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.ProviderConnectionResult
import com.maxim.jarvis.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * UI state for configuring a single [AiProvider], its API key, models, and connection tests.
 */
data class ProviderDetailUiState(
    val isLoading: Boolean = true,
    val provider: AiProvider? = null,
    val models: List<ModelConfig> = emptyList(),
    val selectedModelId: String? = null,
    val hasStoredApiKey: Boolean = false,
    val timeoutSeconds: Int = Constants.READ_TIMEOUT_SECONDS.toInt(),
    val isTestingConnection: Boolean = false,
    val isDiscoveringModels: Boolean = false,
    val lastTestResult: ProviderConnectionResult? = null,
    val deleted: Boolean = false,
    val snackbarMessage: String? = null,
)

/**
 * ViewModel backing [ProviderDetailScreen] for secure API key management,
 * live `testConnection()`, `fetchAvailableModels()`, manual model entry, and parameter editing.
 */
@HiltViewModel
class ProviderDetailViewModel @Inject constructor(
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProviderDetailUiState())
    val uiState: StateFlow<ProviderDetailUiState> = _uiState.asStateFlow()

    private var boundProviderId: String? = null

    fun bind(providerId: String) {
        if (boundProviderId == providerId) return
        boundProviderId = providerId

        viewModelScope.launch {
            val hasKey = aiProviderRepository.hasApiKey(providerId)
            val settings = settingsRepository.getSettings()
            val savedTimeout = settings.extraPreferences[timeoutPrefKey(providerId)]?.toIntOrNull()
                ?: Constants.READ_TIMEOUT_SECONDS.toInt()
            _uiState.update {
                it.copy(
                    hasStoredApiKey = hasKey,
                    timeoutSeconds = savedTimeout,
                )
            }
        }

        viewModelScope.launch {
            combine(
                aiProviderRepository.observeById(providerId),
                modelConfigRepository.observeByProvider(providerId),
            ) { provider, models ->
                provider to models
            }.collect { (provider, models) ->
                _uiState.update { current ->
                    val selected = current.selectedModelId?.takeIf { id -> models.any { it.id == id } }
                        ?: models.firstOrNull { it.isDefault }?.id
                        ?: models.firstOrNull()?.id
                    current.copy(
                        isLoading = false,
                        provider = provider,
                        models = models,
                        selectedModelId = selected,
                        hasStoredApiKey = provider?.hasApiKey ?: current.hasStoredApiKey,
                    )
                }
            }
        }
    }

    fun saveApiKey(apiKey: String) {
        val providerId = boundProviderId ?: return
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            showSnackbar("Enter a valid API key")
            return
        }
        viewModelScope.launch {
            aiProviderRepository.setApiKey(providerId, trimmed)
            _uiState.value.provider?.let { current ->
                aiProviderRepository.update(current.copy(hasApiKey = true))
            }
            _uiState.update { it.copy(hasStoredApiKey = true) }
            showSnackbar("API key saved securely")
        }
    }

    fun removeApiKey() {
        val providerId = boundProviderId ?: return
        viewModelScope.launch {
            aiProviderRepository.clearApiKey(providerId)
            _uiState.value.provider?.let { current ->
                aiProviderRepository.update(
                    current.copy(
                        hasApiKey = false,
                        isConnected = false,
                    ),
                )
            }
            _uiState.update { it.copy(hasStoredApiKey = false) }
            showSnackbar("API key removed")
        }
    }

    fun updateEndpointConfig(baseUrl: String, timeoutSeconds: Int) {
        val provider = _uiState.value.provider ?: return
        val cleanUrl = baseUrl.trim().removeSuffix("/")
        val clampedTimeout = timeoutSeconds.coerceIn(5, 300)
        viewModelScope.launch {
            aiProviderRepository.update(provider.copy(baseUrl = cleanUrl))
            settingsRepository.updateSettings { current ->
                val extra = current.extraPreferences.toMutableMap()
                extra[timeoutPrefKey(provider.id)] = clampedTimeout.toString()
                current.copy(
                    extraPreferences = extra,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
            _uiState.update { it.copy(timeoutSeconds = clampedTimeout) }
            showSnackbar("Endpoint configuration saved")
        }
    }

    fun testConnection() {
        val providerId = boundProviderId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true) }
            val result = try {
                aiProviderRepository.testConnection(providerId)
            } catch (t: Throwable) {
                Timber.e(t, "Connection test threw exception")
                ProviderConnectionResult(
                    providerId = providerId,
                    isConnected = false,
                    errorMessage = t.message ?: "Connection failed",
                    testedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    lastTestResult = result,
                )
            }
        }
    }

    fun discoverModels() {
        val providerId = boundProviderId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDiscoveringModels = true) }
            try {
                val discovered = aiProviderRepository.fetchAvailableModels(providerId)
                if (discovered.isEmpty()) {
                    showSnackbar("No models returned by provider")
                } else {
                    val existingByModelId = _uiState.value.models.associateBy { it.modelId }
                    val merged = discovered.map { item ->
                        existingByModelId[item.modelId] ?: item
                    }
                    modelConfigRepository.insertAll(merged)
                    showSnackbar("Discovered ${discovered.size} model(s)")
                }
            } catch (t: Throwable) {
                Timber.e(t, "Model discovery failed")
                showSnackbar("Discovery failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isDiscoveringModels = false) }
            }
        }
    }

    fun addManualModel(
        modelId: String,
        displayName: String,
        taskType: TaskType,
    ) {
        val providerId = boundProviderId ?: return
        val cleanId = modelId.trim()
        if (cleanId.isEmpty()) {
            showSnackbar("Model ID cannot be blank")
            return
        }
        viewModelScope.launch {
            val model = ModelConfig(
                id = UUID.randomUUID().toString(),
                providerId = providerId,
                modelId = cleanId,
                displayName = displayName.trim().ifBlank { cleanId },
                taskType = taskType,
                isDefault = _uiState.value.models.isEmpty(),
            )
            modelConfigRepository.insert(model)
            _uiState.update { it.copy(selectedModelId = model.id) }
            showSnackbar("Added model \"${model.displayName}\"")
        }
    }

    fun selectModel(model: ModelConfig) {
        _uiState.update { it.copy(selectedModelId = model.id) }
        viewModelScope.launch {
            modelConfigRepository.setDefaultModel(model.id)
        }
    }

    fun updateModelParameters(updated: ModelConfig) {
        viewModelScope.launch {
            modelConfigRepository.update(updated)
            showSnackbar("Saved parameters for ${updated.displayName}")
        }
    }

    fun deleteModel(model: ModelConfig) {
        viewModelScope.launch {
            modelConfigRepository.delete(model)
            showSnackbar("Removed ${model.displayName}")
        }
    }

    fun deleteCustomProvider() {
        val provider = _uiState.value.provider ?: return
        viewModelScope.launch {
            aiProviderRepository.clearApiKey(provider.id)
            modelConfigRepository.deleteByProvider(provider.id)
            aiProviderRepository.delete(provider)
            _uiState.update { it.copy(deleted = true) }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun timeoutPrefKey(providerId: String) = "provider_timeout_$providerId"
}
