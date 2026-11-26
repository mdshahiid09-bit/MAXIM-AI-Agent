package com.maxim.jarvis.feature.personas

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.agent.persona.DefaultPersonas
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.memory.MemoryManager
import com.maxim.jarvis.domain.model.EnergyLevel
import com.maxim.jarvis.domain.model.InstructionCategory
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.PersonaInstruction
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.VoiceConfig
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt

data class PersonaDetailUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val isBuiltIn: Boolean = false,
    val personaId: String = UUID.randomUUID().toString(),
    val name: String = "",
    val displayName: String = "",
    val description: String = "",
    val personality: String = "",
    val systemPrompt: String = "",
    val customInstructions: String = "",
    val voiceId: String = VoiceConfig.DEFAULT_VOICE_ID,
    val language: String = VoiceConfig.DEFAULT_LANGUAGE,
    val avatarPath: String? = PersonaAvatarPreset.Robot.key,
    val responseStyle: ResponseStyle = ResponseStyle.Balanced,
    val emotionIntensity: Float = 0.5f,
    val energyLevel: EnergyLevel = EnergyLevel.Moderate,
    val perPersonaMemoryEnabled: Boolean = true,
    val instructions: List<PersonaInstruction> = emptyList(),
    val isActive: Boolean = false,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L,
    val isSaving: Boolean = false,
    val validationError: String? = null,
    val previewResponse: String = "",
)

sealed interface PersonaDetailEvent {
    data class ShowMessage(val message: String) : PersonaDetailEvent
    data object SavedAndNavigateBack : PersonaDetailEvent
}

@HiltViewModel
class PersonaDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val memoryManager: MemoryManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PersonaDetailUiState())
    val uiState: StateFlow<PersonaDetailUiState> = _uiState.asStateFlow()

    private val _events = Channel<PersonaDetailEvent>(Channel.BUFFERED)
    val events: Flow<PersonaDetailEvent> = _events.receiveAsFlow()

    private var loadedPersonaId: String? = null
    private val removedInstructionIds = mutableSetOf<String>()

    init {
        val navPersonaId = savedStateHandle.get<String>("personaId")
        if (!navPersonaId.isNullOrBlank()) {
            loadPersona(navPersonaId)
        }
    }

    fun loadPersona(personaId: String) {
        if (loadedPersonaId == personaId && !_uiState.value.isLoading) return
        loadedPersonaId = personaId

        if (personaId == PersonasViewModel.NEW_PERSONA_ID || personaId.isBlank()) {
            val newId = UUID.randomUUID().toString()
            _uiState.update {
                PersonaDetailUiState(
                    isLoading = false,
                    isNew = true,
                    isBuiltIn = false,
                    personaId = newId,
                    createdAt = DateTimeUtil.nowEpochMillis(),
                )
            }
            generateSamplePreview()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val (persona, memoryEnabled) = withContext(ioDispatcher) {
                    val found = personaRepository.getPersonaWithInstructions(personaId)
                        ?: personaRepository.getById(personaId)
                        ?: DefaultPersonas.findById(personaId)
                    val settings = settingsRepository.getSettings()
                    val memKey = MemoryManager.personaMemoryPreferenceKey(personaId)
                    val memEnabled = settings.extraPreferences[memKey]?.toBooleanStrictOrNull() ?: true
                    found to memEnabled
                }

                if (persona == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNew = true,
                            personaId = personaId,
                            createdAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                } else {
                    _uiState.update {
                        PersonaDetailUiState(
                            isLoading = false,
                            isNew = false,
                            isBuiltIn = PersonasViewModel.isProtectedBuiltIn(persona),
                            personaId = persona.id,
                            name = persona.name,
                            displayName = persona.displayName,
                            description = persona.description,
                            personality = persona.personality,
                            systemPrompt = persona.systemPrompt,
                            customInstructions = persona.customInstructions,
                            voiceId = persona.voiceId ?: persona.voiceConfig.voiceId,
                            language = persona.language,
                            avatarPath = persona.avatarPath ?: PersonaAvatarPreset.Robot.key,
                            responseStyle = persona.responseStyle,
                            emotionIntensity = persona.emotionIntensity,
                            energyLevel = persona.energyLevel,
                            perPersonaMemoryEnabled = memoryEnabled,
                            instructions = persona.instructions.sortedByDescending { inst -> inst.priority },
                            isActive = persona.isActive,
                            isDefault = persona.isDefault,
                            createdAt = persona.createdAt,
                        )
                    }
                    generateSamplePreview()
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to load persona %s", personaId)
                _uiState.update { it.copy(isLoading = false) }
                _events.send(PersonaDetailEvent.ShowMessage("Failed to load persona"))
            }
        }
    }

    fun updateName(value: String) {
        _uiState.update { state ->
            val updatedDisplayName = if (state.isNew && (state.displayName.isBlank() || state.displayName == state.name)) {
                value
            } else {
                state.displayName
            }
            state.copy(name = value, displayName = updatedDisplayName, validationError = null)
        }
    }

    fun updateDisplayName(value: String) {
        _uiState.update { it.copy(displayName = value, validationError = null) }
    }

    fun updateDescription(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun updatePersonality(value: String) {
        _uiState.update { it.copy(personality = value) }
    }

    fun updateSystemPrompt(value: String) {
        _uiState.update { it.copy(systemPrompt = value) }
    }

    fun updateCustomInstructions(value: String) {
        _uiState.update { it.copy(customInstructions = value) }
    }

    fun updateVoiceId(value: String) {
        _uiState.update { it.copy(voiceId = value) }
    }

    fun updateLanguage(value: String) {
        _uiState.update { it.copy(language = value) }
    }

    fun updateAvatarPath(value: String?) {
        _uiState.update { it.copy(avatarPath = value) }
    }

    fun updateResponseStyle(style: ResponseStyle) {
        _uiState.update { it.copy(responseStyle = style) }
        generateSamplePreview()
    }

    fun updateEmotionIntensity(intensity: Float) {
        _uiState.update { it.copy(emotionIntensity = intensity.coerceIn(0f, 1f)) }
        generateSamplePreview()
    }

    fun updateEnergyLevel(level: EnergyLevel) {
        _uiState.update { it.copy(energyLevel = level) }
        generateSamplePreview()
    }

    fun updatePerPersonaMemoryEnabled(enabled: Boolean) {
        _uiState.update { it.copy(perPersonaMemoryEnabled = enabled) }
    }

    fun upsertInstruction(
        id: String?,
        title: String,
        instructionText: String,
        category: InstructionCategory,
        priority: Int,
    ) {
        val cleanTitle = title.trim()
        val cleanBody = instructionText.trim()
        if (cleanTitle.isEmpty() || cleanBody.isEmpty()) return

        val now = DateTimeUtil.nowEpochMillis()
        _uiState.update { state ->
            val currentList = state.instructions.toMutableList()
            val existingIndex = if (id != null) currentList.indexOfFirst { it.id == id } else -1
            if (existingIndex >= 0) {
                val existing = currentList[existingIndex]
                currentList[existingIndex] = existing.copy(
                    title = cleanTitle,
                    instruction = cleanBody,
                    category = category,
                    priority = priority,
                    updatedAt = now,
                )
            } else {
                currentList.add(
                    PersonaInstruction(
                        id = UUID.randomUUID().toString(),
                        personaId = state.personaId,
                        title = cleanTitle,
                        instruction = cleanBody,
                        category = category,
                        priority = priority,
                        isEnabled = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
            state.copy(instructions = currentList.sortedByDescending { it.priority })
        }
        generateSamplePreview()
    }

    fun toggleInstructionEnabled(instructionId: String) {
        val now = DateTimeUtil.nowEpochMillis()
        _uiState.update { state ->
            val updated = state.instructions.map { item ->
                if (item.id == instructionId) {
                    item.copy(isEnabled = !item.isEnabled, updatedAt = now)
                } else {
                    item
                }
            }
            state.copy(instructions = updated)
        }
    }

    fun deleteInstruction(instructionId: String) {
        removedInstructionIds.add(instructionId)
        _uiState.update { state ->
            state.copy(instructions = state.instructions.filterNot { it.id == instructionId })
        }
    }

    fun generateSamplePreview() {
        val state = _uiState.value
        val speaker = state.displayName.ifBlank { state.name.ifBlank { "Assistant" } }
        val intensityPct = (state.emotionIntensity * 100).roundToInt()

        val opener = when (state.energyLevel) {
            EnergyLevel.Low -> "Steady and clear."
            EnergyLevel.Moderate -> "Ready when you are."
            EnergyLevel.High -> "Locked in and ready to move."
            EnergyLevel.Dynamic -> "Systems charged—let's build something sharp!"
        }

        val body = when (state.responseStyle) {
            ResponseStyle.Concise ->
                "[$speaker • ${state.language}] $opener Here is the direct answer in 2 steps."
            ResponseStyle.Balanced ->
                "[$speaker • ${state.language}] $opener I've reviewed your context and prepared a clear, practical plan."
            ResponseStyle.Detailed ->
                "[$speaker • ${state.language}] $opener Let's walk through the reasoning, edge cases, and next actions step by step."
            ResponseStyle.Technical ->
                "[$speaker • ${state.language}] $opener Diagnostics nominal. Architecture verified; ready for implementation."
            ResponseStyle.Conversational ->
                "[$speaker • ${state.language}] $opener Hey! Tell me what's on your mind and we'll tackle it together."
        }

        val traitNote = if (state.personality.isNotBlank()) {
            "\nTone profile: ${state.personality.trim().take(90)} (Emotion $intensityPct%)"
        } else {
            "\nEmotion intensity: $intensityPct% • ${state.energyLevel.displayName}"
        }

        _uiState.update { it.copy(previewResponse = body + traitNote) }
    }

    fun savePersona() {
        val state = _uiState.value
        val trimmedName = state.name.trim()
        val trimmedDisplay = state.displayName.trim().ifBlank { trimmedName }
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(validationError = "Persona name is required") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, validationError = null) }
            try {
                withContext(ioDispatcher) {
                    val now = DateTimeUtil.nowEpochMillis()
                    val normalizedInstructions = state.instructions.map { item ->
                        item.copy(personaId = state.personaId, updatedAt = now)
                    }
                    val persona = Persona(
                        id = state.personaId,
                        name = trimmedName,
                        displayName = trimmedDisplay,
                        description = state.description.trim(),
                        personality = state.personality.trim(),
                        voiceId = state.voiceId.trim().ifBlank { VoiceConfig.DEFAULT_VOICE_ID },
                        language = state.language.trim().ifBlank { VoiceConfig.DEFAULT_LANGUAGE },
                        avatarPath = state.avatarPath,
                        systemPrompt = state.systemPrompt.trim(),
                        customInstructions = state.customInstructions.trim(),
                        instructions = normalizedInstructions,
                        responseStyle = state.responseStyle,
                        emotionIntensity = state.emotionIntensity,
                        energyLevel = state.energyLevel,
                        voiceConfig = VoiceConfig(
                            voiceId = state.voiceId.trim().ifBlank { VoiceConfig.DEFAULT_VOICE_ID },
                            emotionIntensity = state.emotionIntensity,
                            language = state.language.trim().ifBlank { VoiceConfig.DEFAULT_LANGUAGE },
                        ).normalized(),
                        isDefault = state.isDefault,
                        isActive = state.isActive,
                        createdAt = if (state.createdAt > 0L) state.createdAt else now,
                        updatedAt = now,
                    )

                    if (state.isNew) {
                        personaRepository.insert(persona)
                    } else {
                        personaRepository.update(persona)
                    }

                    removedInstructionIds.forEach { removedId ->
                        personaRepository.deleteInstructionById(removedId)
                    }
                    removedInstructionIds.clear()

                    normalizedInstructions.forEach { instruction ->
                        personaRepository.saveInstruction(instruction)
                    }

                    memoryManager.setPersonaMemoryEnabled(
                        personaId = persona.id,
                        enabled = state.perPersonaMemoryEnabled,
                    )
                }

                _uiState.update { it.copy(isSaving = false, isNew = false) }
                _events.send(PersonaDetailEvent.ShowMessage("Saved $trimmedDisplay"))
                _events.send(PersonaDetailEvent.SavedAndNavigateBack)
            } catch (t: Throwable) {
                Timber.e(t, "Failed to save persona")
                _uiState.update { it.copy(isSaving = false) }
                _events.send(
                    PersonaDetailEvent.ShowMessage(t.localizedMessage ?: "Failed to save persona"),
                )
            }
        }
    }

    companion object {
        val VOICE_OPTIONS = listOf(
            "maxim_male_confident" to "MAXIM Confident",
            "kelly_female_warm" to "KELLY Warm",
            VoiceConfig.DEFAULT_VOICE_ID to "Studio Default",
            "neutral_analytical" to "Neutral Analytical",
            "bright_companion" to "Bright Companion",
        )

        val LANGUAGE_OPTIONS = listOf(
            "en-US",
            "en-IN",
            "en-GB",
            "hi-IN",
            "es-ES",
        )
    }
}
