package com.maxim.jarvis.feature.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.memory.MemoryManager
import com.maxim.jarvis.core.security.AppLockManager
import com.maxim.jarvis.core.security.AppLockState
import com.maxim.jarvis.core.security.SecureStorage
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.MessageRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

enum class PrivacyDataCategory(
    val title: String,
    val description: String,
) {
    Conversations(
        title = "Conversations & Messages",
        description = "All chat threads and message history stored in local Room database.",
    ),
    Memories(
        title = "Long-Term Memories",
        description = "Saved user preferences, facts, and instructions.",
    ),
    CustomPersonas(
        title = "Custom Personas",
        description = "User-created AI personas (built-in MAXIM & KELLY remain intact).",
    ),
    AutomationHistory(
        title = "Automation & Task History",
        description = "Saved automation routines, reminders, and agent task logs.",
    ),
    ApiKeys(
        title = "Stored API Keys",
        description = "Encrypted provider keys in Android Keystore-backed storage.",
    ),
    SettingsAndProfile(
        title = "App Settings & Profile",
        description = "Preferences, consent flags, and user profile metadata.",
    ),
}

data class PrivacyUiState(
    val isLoading: Boolean = true,
    val aiProviderConsent: Boolean = true,
    val memoryAutoSave: Boolean = true,
    val sensitiveNotificationRedaction: Boolean = true,
    val telemetryOptIn: Boolean = false,
    val storedProviderKeyCount: Int = 0,
    val storedProviderIds: Set<String> = emptySet(),
    val appLockState: AppLockState? = null,
    val selectedDeleteCategories: Set<PrivacyDataCategory> = emptySet(),
    val pendingDeleteSelectedConfirmation: Boolean = false,
    val pendingWipeAllConfirmation: Boolean = false,
    val isProcessingAction: Boolean = false,
    val exportedDataJson: String? = null,
)

sealed interface PrivacyEvent {
    data class ShowMessage(val message: String) : PrivacyEvent
}

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
    private val messageRepository: MessageRepository,
    private val personaRepository: PersonaRepository,
    private val automationRepository: AutomationRepository,
    private val downloadRepository: DownloadRepository,
    private val memoryManager: MemoryManager,
    private val secureStorage: SecureStorage,
    private val appLockManager: AppLockManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val selectedCategoriesFlow = MutableStateFlow<Set<PrivacyDataCategory>>(emptySet())
    private val pendingDeleteSelectedFlow = MutableStateFlow(false)
    private val pendingWipeAllFlow = MutableStateFlow(false)
    private val isProcessingFlow = MutableStateFlow(false)
    private val exportedJsonFlow = MutableStateFlow<String?>(null)

    private val _events = Channel<PrivacyEvent>(Channel.BUFFERED)
    val events: Flow<PrivacyEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<PrivacyUiState> = combine(
        settingsRepository.observeSettings(),
        secureStorage.storedProviderIds,
        appLockManager.lockState,
        selectedCategoriesFlow,
        isProcessingFlow,
    ) { settings, providerIds, lockState, selectedCategories, isProcessing ->
        PrivacyUiState(
            isLoading = false,
            aiProviderConsent = settings.extraPreferences[KEY_AI_PROVIDER_CONSENT]
                ?.toBooleanStrictOrNull() ?: true,
            memoryAutoSave = settings.autoSaveMemory,
            sensitiveNotificationRedaction = settings.extraPreferences[KEY_SENSITIVE_NOTIFICATION_REDACTION]
                ?.toBooleanStrictOrNull() ?: true,
            telemetryOptIn = settings.telemetryOptIn,
            storedProviderKeyCount = providerIds.size,
            storedProviderIds = providerIds,
            appLockState = lockState,
            selectedDeleteCategories = selectedCategories,
            isProcessingAction = isProcessing,
        )
    }.combine(pendingDeleteSelectedFlow) { state, pendingSelected ->
        state.copy(pendingDeleteSelectedConfirmation = pendingSelected)
    }.combine(pendingWipeAllFlow) { state, pendingWipe ->
        state.copy(pendingWipeAllConfirmation = pendingWipe)
    }.combine(exportedJsonFlow) { state, exportedJson ->
        state.copy(exportedDataJson = exportedJson)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PrivacyUiState(),
    )

    fun setAiProviderConsent(enabled: Boolean) {
        updateExtraPreference(KEY_AI_PROVIDER_CONSENT, enabled)
    }

    fun setMemoryAutoSave(enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            autoSaveMemory = enabled,
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update memoryAutoSave")
                _events.send(PrivacyEvent.ShowMessage("Unable to update setting"))
            }
        }
    }

    fun setSensitiveNotificationRedaction(enabled: Boolean) {
        updateExtraPreference(KEY_SENSITIVE_NOTIFICATION_REDACTION, enabled)
    }

    fun setTelemetryOptIn(enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            telemetryOptIn = enabled,
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update telemetryOptIn")
                _events.send(PrivacyEvent.ShowMessage("Unable to update setting"))
            }
        }
    }

    fun toggleDeleteCategory(category: PrivacyDataCategory) {
        val current = selectedCategoriesFlow.value.toMutableSet()
        if (!current.add(category)) {
            current.remove(category)
        }
        selectedCategoriesFlow.value = current
    }

    fun requestDeleteSelected() {
        if (selectedCategoriesFlow.value.isNotEmpty()) {
            pendingDeleteSelectedFlow.value = true
        }
    }

    fun dismissDeleteSelectedDialog() {
        pendingDeleteSelectedFlow.value = false
    }

    fun confirmDeleteSelected() {
        val categories = selectedCategoriesFlow.value
        pendingDeleteSelectedFlow.value = false
        if (categories.isEmpty()) return

        viewModelScope.launch {
            isProcessingFlow.value = true
            try {
                withContext(ioDispatcher) {
                    categories.forEach { category ->
                        when (category) {
                            PrivacyDataCategory.Conversations -> {
                                messageRepository.deleteAll()
                                conversationRepository.deleteAll()
                            }
                            PrivacyDataCategory.Memories -> {
                                memoryRepository.deleteAll()
                            }
                            PrivacyDataCategory.CustomPersonas -> {
                                val allPersonas = personaRepository.getAll()
                                allPersonas.filter { !it.isDefault }.forEach { custom ->
                                    personaRepository.deleteById(custom.id)
                                }
                            }
                            PrivacyDataCategory.AutomationHistory -> {
                                automationRepository.deleteAllRoutines()
                                automationRepository.clearTaskHistory()
                            }
                            PrivacyDataCategory.ApiKeys -> {
                                secureStorage.clearAllKeys()
                            }
                            PrivacyDataCategory.SettingsAndProfile -> {
                                settingsRepository.resetToDefaults()
                            }
                        }
                    }
                }
                selectedCategoriesFlow.value = emptySet()
                _events.send(
                    PrivacyEvent.ShowMessage("Deleted ${categories.size} selected data categories"),
                )
            } catch (t: Throwable) {
                Timber.e(t, "Failed to delete selected categories")
                _events.send(PrivacyEvent.ShowMessage("Failed to delete selected data"))
            } finally {
                isProcessingFlow.value = false
            }
        }
    }

    fun requestWipeAllData() {
        pendingWipeAllFlow.value = true
    }

    fun dismissWipeAllDialog() {
        pendingWipeAllFlow.value = false
    }

    fun confirmWipeAllData() {
        pendingWipeAllFlow.value = false
        viewModelScope.launch {
            isProcessingFlow.value = true
            try {
                withContext(ioDispatcher) {
                    messageRepository.deleteAll()
                    conversationRepository.deleteAll()
                    memoryRepository.deleteAll()
                    personaRepository.deleteAll()
                    automationRepository.deleteAllRoutines()
                    automationRepository.clearTaskHistory()
                    downloadRepository.deleteAll()
                    secureStorage.clearAllKeys()
                    appLockManager.clearAllLocks()
                    settingsRepository.resetToDefaults()
                }
                selectedCategoriesFlow.value = emptySet()
                _events.send(PrivacyEvent.ShowMessage("All local data wiped"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to wipe all local data")
                _events.send(PrivacyEvent.ShowMessage("Failed to wipe all data"))
            } finally {
                isProcessingFlow.value = false
            }
        }
    }

    fun exportMyData() {
        viewModelScope.launch {
            isProcessingFlow.value = true
            try {
                val exportJson = withContext(ioDispatcher) {
                    val settings = settingsRepository.getSettings()
                    val profile = settingsRepository.getUserProfile()
                    val personas = personaRepository.getAll()
                    val conversations = conversationRepository.observeAll().first()
                    val memoriesJson = JSONObject(memoryManager.exportMemoriesJson())

                    val root = JSONObject().apply {
                        put("version", 1)
                        put("exportedAt", DateTimeUtil.formatIso8601(DateTimeUtil.nowEpochMillis()))
                        put("note", "API keys are excluded from data exports for security.")
                        put(
                            "userProfile",
                            JSONObject().apply {
                                put("name", profile.name)
                                put("preferredName", profile.preferredName)
                                put("occupation", profile.occupation)
                                put("interests", JSONArray(profile.interests))
                                put("goals", JSONArray(profile.goals))
                            },
                        )
                        put(
                            "settings",
                            JSONObject().apply {
                                put("themeMode", settings.themeMode.storageKey)
                                put("memoryEnabled", settings.memoryEnabled)
                                put("autoSaveMemory", settings.autoSaveMemory)
                                put("telemetryOptIn", settings.telemetryOptIn)
                                put("voiceEnabled", settings.voiceEnabled)
                                put("biometricLockEnabled", settings.biometricLockEnabled)
                            },
                        )
                        put(
                            "personas",
                            JSONArray().apply {
                                personas.forEach { p ->
                                    put(
                                        JSONObject().apply {
                                            put("id", p.id)
                                            put("name", p.name)
                                            put("displayName", p.displayName)
                                            put("description", p.description)
                                            put("language", p.language)
                                            put("isDefault", p.isDefault)
                                        },
                                    )
                                }
                            },
                        )
                        put(
                            "conversations",
                            JSONArray().apply {
                                conversations.forEach { c ->
                                    put(
                                        JSONObject().apply {
                                            put("id", c.id)
                                            put("title", c.title)
                                            put("personaId", c.personaId)
                                            put("messageCount", c.messageCount)
                                            put("updatedAt", c.updatedAt)
                                        },
                                    )
                                }
                            },
                        )
                        put("memories", memoriesJson.optJSONArray("memories") ?: JSONArray())
                    }
                    root.toString(2)
                }
                exportedJsonFlow.value = exportJson
            } catch (t: Throwable) {
                Timber.e(t, "Failed to export user data")
                _events.send(PrivacyEvent.ShowMessage("Failed to export user data"))
            } finally {
                isProcessingFlow.value = false
            }
        }
    }

    fun dismissExportPreview() {
        exportedJsonFlow.value = null
    }

    private fun updateExtraPreference(key: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            extraPreferences = current.extraPreferences + (key to enabled.toString()),
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update preference %s", key)
                _events.send(PrivacyEvent.ShowMessage("Unable to update preference"))
            }
        }
    }

    companion object {
        const val KEY_AI_PROVIDER_CONSENT = "privacy_ai_provider_consent"
        const val KEY_SENSITIVE_NOTIFICATION_REDACTION = "privacy_sensitive_notification_redaction"
    }
}
