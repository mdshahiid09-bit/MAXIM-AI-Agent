package com.maxim.jarvis.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.core.voice.TextToSpeechManager
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.ProviderConnectionResult
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.SwitchPersonaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Voice language preset offered during onboarding.
 */
enum class VoiceLanguageOption(
    val label: String,
    val subtitle: String,
    val languageTag: String,
    val previewSample: String,
) {
    Hinglish(
        label = "Hinglish",
        subtitle = "Natural Hindi + English conversational mix",
        languageTag = "en-IN",
        previewSample = "Namaste! Main MAXIM hoon, aapka personal AI assistant. Sab systems ready hain.",
    ),
    English(
        label = "English",
        subtitle = "Clear international English voice",
        languageTag = "en-US",
        previewSample = "Hello! I am MAXIM, your personal AI assistant. All systems are online.",
    ),
    Hindi(
        label = "Hindi",
        subtitle = "Pure Hindi speech synthesis",
        languageTag = "hi-IN",
        previewSample = "Namaste! Main MAXIM hoon. Aapki sahayata ke liye taiyar hoon.",
    ),
}

/**
 * Immutable UI state for the 9-step onboarding flow.
 */
data class OnboardingUiState(
    val userName: String = "",
    val nickname: String = "",
    val occupation: String = "",
    val personas: List<Persona> = emptyList(),
    val selectedPersonaKey: String = "maxim",
    val selectedVoiceLanguage: VoiceLanguageOption = VoiceLanguageOption.Hinglish,
    val autoSpeakResponses: Boolean = true,
    val isSpeakingPreview: Boolean = false,
    val providers: List<AiProvider> = emptyList(),
    val selectedProviderId: String? = null,
    val apiKeyInput: String = "",
    val isTestingConnection: Boolean = false,
    val connectionResult: ProviderConnectionResult? = null,
    val providerConfiguredLater: Boolean = false,
    val microphoneGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val memoryEnabled: Boolean = true,
    val autoSaveMemory: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val telemetryOptIn: Boolean = false,
    val isCompleting: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val selectedProvider: AiProvider?
        get() = providers.firstOrNull { it.id == selectedProviderId } ?: providers.firstOrNull()
}

/**
 * Coordinates user profile setup, persona selection, voice & language preview, AI provider
 * API key & real connection testing, optional permissions, and memory/privacy preferences.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val personaRepository: PersonaRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val switchPersonaUseCase: SwitchPersonaUseCase,
    private val textToSpeechManager: TextToSpeechManager,
    private val permissionManager: PermissionManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
        observePersonas()
        observeProviders()
        observeTtsState()
        refreshPermissions()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            runCatching {
                val settings = settingsRepository.getSettings()
                val profile = settingsRepository.getUserProfile()
                val savedLang = settings.extraPreferences[KEY_VOICE_LANGUAGE]
                val voiceOption = VoiceLanguageOption.entries.firstOrNull {
                    it.name.equals(savedLang, ignoreCase = true) ||
                        it.languageTag.equals(savedLang, ignoreCase = true)
                } ?: VoiceLanguageOption.Hinglish

                _uiState.update { state ->
                    state.copy(
                        userName = profile.name.takeIf { it != "User" }.orEmpty(),
                        nickname = profile.preferredName.takeIf { it != "User" && it != profile.name }.orEmpty(),
                        occupation = profile.occupation,
                        selectedVoiceLanguage = voiceOption,
                        autoSpeakResponses = settings.autoSpeakResponses,
                        memoryEnabled = settings.memoryEnabled,
                        autoSaveMemory = settings.autoSaveMemory,
                        biometricLockEnabled = settings.biometricLockEnabled,
                        telemetryOptIn = settings.telemetryOptIn,
                        selectedProviderId = settings.defaultProviderId,
                    )
                }
            }.onFailure { error ->
                Timber.e(error, "Failed to load onboarding initial data")
            }
        }
    }

    private fun observePersonas() {
        viewModelScope.launch {
            personaRepository.observeAll().collectLatest { list ->
                val active = list.firstOrNull { it.isActive }
                val activeKey = when {
                    active?.name?.contains("kelly", ignoreCase = true) == true -> "kelly"
                    active != null -> "maxim"
                    else -> _uiState.value.selectedPersonaKey
                }
                _uiState.update { it.copy(personas = list, selectedPersonaKey = activeKey) }
            }
        }
    }

    private fun observeProviders() {
        viewModelScope.launch {
            aiProviderRepository.observeAll().collectLatest { providers ->
                _uiState.update { state ->
                    val resolvedId = state.selectedProviderId
                        ?.takeIf { id -> providers.any { it.id == id } }
                        ?: providers.firstOrNull()?.id
                    state.copy(
                        providers = providers,
                        selectedProviderId = resolvedId,
                    )
                }
            }
        }
    }

    private fun observeTtsState() {
        viewModelScope.launch {
            textToSpeechManager.isSpeaking.collectLatest { speaking ->
                _uiState.update { it.copy(isSpeakingPreview = speaking) }
            }
        }
    }

    fun updateUserName(value: String) {
        _uiState.update { it.copy(userName = value) }
    }

    fun updateNickname(value: String) {
        _uiState.update { it.copy(nickname = value) }
    }

    fun updateOccupation(value: String) {
        _uiState.update { it.copy(occupation = value) }
    }

    fun selectPersona(personaKey: String) {
        _uiState.update { it.copy(selectedPersonaKey = personaKey) }
        val matchingPersona = _uiState.value.personas.firstOrNull { persona ->
            persona.name.equals(personaKey, ignoreCase = true) ||
                persona.displayName.contains(personaKey, ignoreCase = true) ||
                persona.id.equals(personaKey, ignoreCase = true)
        }
        if (matchingPersona != null) {
            viewModelScope.launch {
                switchPersonaUseCase(matchingPersona.id)
            }
        }
    }

    fun selectVoiceLanguage(option: VoiceLanguageOption) {
        _uiState.update { it.copy(selectedVoiceLanguage = option) }
    }

    fun setAutoSpeakResponses(enabled: Boolean) {
        _uiState.update { it.copy(autoSpeakResponses = enabled) }
    }

    fun previewVoice() {
        val state = _uiState.value
        if (state.isSpeakingPreview) {
            textToSpeechManager.stop()
            return
        }
        val config = VoiceConfig(
            language = state.selectedVoiceLanguage.languageTag,
            pitch = if (state.selectedPersonaKey == "kelly") 1.12f else 0.96f,
            speed = 1.0f,
        )
        textToSpeechManager.speak(
            text = state.selectedVoiceLanguage.previewSample,
            voiceConfig = config,
        )
    }

    fun stopVoicePreview() {
        textToSpeechManager.stop()
    }

    fun selectProvider(providerId: String) {
        _uiState.update {
            it.copy(
                selectedProviderId = providerId,
                connectionResult = null,
                providerConfiguredLater = false,
            )
        }
    }

    fun updateApiKeyInput(value: String) {
        _uiState.update {
            it.copy(
                apiKeyInput = value,
                connectionResult = null,
                providerConfiguredLater = false,
            )
        }
    }

    fun testProviderConnection() {
        val state = _uiState.value
        val provider = state.selectedProvider
        if (provider == null) {
            _uiState.update { it.copy(snackbarMessage = "No AI provider available to test.") }
            return
        }

        val trimmedKey = state.apiKeyInput.trim()
        if (provider.type.requiresApiKey && trimmedKey.isBlank() && !provider.hasApiKey) {
            _uiState.update { it.copy(snackbarMessage = "Enter an API key for ${provider.name} first.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionResult = null) }
            runCatching {
                if (trimmedKey.isNotBlank()) {
                    aiProviderRepository.setApiKey(provider.id, trimmedKey)
                }
                val result = aiProviderRepository.testConnection(provider.id)
                if (result.isConnected) {
                    val defaultModelId = provider.models.firstOrNull()?.id
                    settingsRepository.setDefaultProviderAndModel(provider.id, defaultModelId)
                }
                result
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionResult = result,
                        snackbarMessage = if (result.isConnected) {
                            "Connected to ${provider.name} (${result.latencyMs} ms)"
                        } else {
                            result.errorMessage ?: "Connection failed for ${provider.name}"
                        },
                    )
                }
            }.onFailure { error ->
                Timber.e(error, "Provider connection test failed")
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        snackbarMessage = error.message ?: "Connection test failed.",
                    )
                }
            }
        }
    }

    fun configureProviderLater() {
        _uiState.update { it.copy(providerConfiguredLater = true) }
    }

    fun refreshPermissions() {
        _uiState.update {
            it.copy(
                microphoneGranted = permissionManager.isGranted(MaximPermission.Microphone),
                notificationsGranted = permissionManager.isGranted(MaximPermission.Notifications),
            )
        }
    }

    fun openNotificationSettingsFallback() {
        permissionManager.openSettings(MaximPermission.Notifications)
    }

    fun setMemoryEnabled(enabled: Boolean) {
        _uiState.update { it.copy(memoryEnabled = enabled) }
    }

    fun setAutoSaveMemory(enabled: Boolean) {
        _uiState.update { it.copy(autoSaveMemory = enabled) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        _uiState.update { it.copy(biometricLockEnabled = enabled) }
    }

    fun setTelemetryOptIn(enabled: Boolean) {
        _uiState.update { it.copy(telemetryOptIn = enabled) }
    }

    fun completeOnboarding(onCompleted: () -> Unit) {
        if (_uiState.value.isCompleting) return
        _uiState.update { it.copy(isCompleting = true) }

        viewModelScope.launch {
            runCatching {
                persistPreferences(completed = true)
            }.onSuccess {
                _uiState.update { it.copy(isCompleting = false) }
                textToSpeechManager.stop()
                onCompleted()
            }.onFailure { error ->
                Timber.e(error, "Failed to complete onboarding")
                _uiState.update {
                    it.copy(
                        isCompleting = false,
                        snackbarMessage = error.message ?: "Unable to save onboarding settings.",
                    )
                }
            }
        }
    }

    fun skipOnboarding(onCompleted: () -> Unit) {
        completeOnboarding(onCompleted)
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private suspend fun persistPreferences(completed: Boolean) {
        val state = _uiState.value
        val resolvedName = state.userName.trim().ifBlank { "User" }
        val resolvedNickname = state.nickname.trim().ifBlank { resolvedName }

        val currentProfile = settingsRepository.getUserProfile()
        settingsRepository.updateUserProfile(
            currentProfile.copy(
                name = resolvedName,
                preferredName = resolvedNickname,
                occupation = state.occupation.trim(),
                preferredLanguage = state.selectedVoiceLanguage.languageTag,
                onboardingCompleted = completed,
            ),
        )

        val matchingPersona = state.personas.firstOrNull { persona ->
            persona.name.equals(state.selectedPersonaKey, ignoreCase = true) ||
                persona.displayName.contains(state.selectedPersonaKey, ignoreCase = true) ||
                persona.id.equals(state.selectedPersonaKey, ignoreCase = true)
        }
        if (matchingPersona != null) {
            switchPersonaUseCase(matchingPersona.id)
        }

        if (!state.providerConfiguredLater &&
            state.selectedProviderId != null &&
            state.apiKeyInput.isNotBlank()
        ) {
            aiProviderRepository.setApiKey(state.selectedProviderId, state.apiKeyInput.trim())
        }

        settingsRepository.updateSettings { current ->
            val updatedExtra = current.extraPreferences.toMutableMap().apply {
                put(KEY_VOICE_LANGUAGE, state.selectedVoiceLanguage.name)
                put(KEY_DEFAULT_PERSONA_KEY, state.selectedPersonaKey)
            }
            current.copy(
                userName = resolvedNickname,
                activePersonaId = matchingPersona?.id ?: current.activePersonaId,
                defaultProviderId = if (!state.providerConfiguredLater && state.selectedProviderId != null) {
                    state.selectedProviderId
                } else {
                    current.defaultProviderId
                },
                autoSpeakResponses = state.autoSpeakResponses,
                memoryEnabled = state.memoryEnabled,
                autoSaveMemory = state.autoSaveMemory,
                biometricLockEnabled = state.biometricLockEnabled,
                telemetryOptIn = state.telemetryOptIn,
                onboardingCompleted = completed,
                extraPreferences = updatedExtra,
            )
        }
        settingsRepository.setOnboardingCompleted(completed)
    }

    override fun onCleared() {
        textToSpeechManager.stop()
        super.onCleared()
    }

    companion object {
        const val KEY_VOICE_LANGUAGE = "voice_language"
        const val KEY_DEFAULT_PERSONA_KEY = "default_persona_key"
    }
}
