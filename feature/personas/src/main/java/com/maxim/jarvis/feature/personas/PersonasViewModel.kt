package com.maxim.jarvis.feature.personas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.agent.persona.DefaultPersonas
import com.maxim.jarvis.core.agent.persona.PersonaManager
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.SwitchPersonaUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

data class PersonasUiState(
    val isLoading: Boolean = true,
    val personas: List<Persona> = emptyList(),
    val filteredPersonas: List<Persona> = emptyList(),
    val activePersona: Persona? = null,
    val girlfriendModeEnabled: Boolean = false,
    val searchQuery: String = "",
    val pendingDeletePersona: Persona? = null,
    val pendingResetPersona: Persona? = null,
    val errorMessage: String? = null,
)

sealed interface PersonasEvent {
    data class ShowMessage(val message: String) : PersonasEvent
    data class NavigateToDetail(val personaId: String) : PersonasEvent
}

@HiltViewModel
class PersonasViewModel @Inject constructor(
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val switchPersonaUseCase: SwitchPersonaUseCase,
    private val personaManager: PersonaManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val pendingDeleteFlow = MutableStateFlow<Persona?>(null)
    private val pendingResetFlow = MutableStateFlow<Persona?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    private val _events = Channel<PersonasEvent>(Channel.BUFFERED)
    val events: Flow<PersonasEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<PersonasUiState> = combine(
        personaRepository.observeAll(),
        personaRepository.observeActive(),
        settingsRepository.observeSettings(),
        searchQueryFlow,
        pendingDeleteFlow,
    ) { personas, activePersona, settings, query, pendingDelete ->
        val trimmedQuery = query.trim()
        val filtered = if (trimmedQuery.isEmpty()) {
            personas
        } else {
            personas.filter { persona ->
                persona.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    persona.name.contains(trimmedQuery, ignoreCase = true) ||
                    persona.description.contains(trimmedQuery, ignoreCase = true)
            }
        }
        val resolvedActive = activePersona
            ?: personas.firstOrNull { it.isActive }
            ?: personas.firstOrNull { it.id == settings.activePersonaId }
            ?: personas.firstOrNull()

        PersonasUiState(
            isLoading = false,
            personas = personas,
            filteredPersonas = filtered,
            activePersona = resolvedActive,
            girlfriendModeEnabled = settings.extraPreferences[KEY_GIRLFRIEND_MODE]
                ?.toBooleanStrictOrNull() ?: false,
            searchQuery = query,
            pendingDeletePersona = pendingDelete,
        )
    }.combine(pendingResetFlow) { state, pendingReset ->
        state.copy(pendingResetPersona = pendingReset)
    }.combine(errorFlow) { state, error ->
        state.copy(errorMessage = error)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PersonasUiState(),
    )

    init {
        ensureDefaultPersonasSeeded()
    }

    private fun ensureDefaultPersonasSeeded() {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    val existing = personaRepository.getAll()
                    val existingIds = existing.map { it.id }.toSet()
                    val missingDefaults = DefaultPersonas.all().filter { it.id !in existingIds }
                    if (missingDefaults.isNotEmpty()) {
                        val hasActive = existing.any { it.isActive }
                        val toInsert = if (hasActive) {
                            missingDefaults.map { it.copy(isActive = false) }
                        } else {
                            missingDefaults
                        }
                        personaRepository.insertAll(toInsert)
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to seed default personas")
                errorFlow.value = t.localizedMessage ?: "Failed to load personas"
            }
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun switchPersona(personaId: String) {
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                val switched = switchPersonaUseCase(personaId = personaId)
                if (switched.isSuccess) {
                    switched
                } else {
                    personaManager.switchPersona(personaId = personaId)
                }
            }
            result.onSuccess { persona ->
                _events.send(PersonasEvent.ShowMessage("Switched to ${persona.displayName}"))
            }.onFailure { throwable ->
                Timber.e(throwable, "Failed to switch persona %s", personaId)
                _events.send(
                    PersonasEvent.ShowMessage(
                        throwable.localizedMessage ?: "Unable to switch persona",
                    ),
                )
            }
        }
    }

    fun duplicatePersona(persona: Persona) {
        viewModelScope.launch {
            try {
                val duplicated = withContext(ioDispatcher) {
                    val now = DateTimeUtil.nowEpochMillis()
                    val newId = UUID.randomUUID().toString()
                    val copiedInstructions = persona.instructions.map { instruction ->
                        instruction.copy(
                            id = UUID.randomUUID().toString(),
                            personaId = newId,
                            createdAt = now,
                            updatedAt = now,
                        )
                    }
                    val copy = persona.copy(
                        id = newId,
                        name = "${persona.name} Copy",
                        displayName = "${persona.displayName} (Copy)",
                        instructions = copiedInstructions,
                        isDefault = false,
                        isActive = false,
                        createdAt = now,
                        updatedAt = now,
                    )
                    personaRepository.insert(copy)
                    copiedInstructions.forEach { personaRepository.saveInstruction(it) }
                    copy
                }
                _events.send(PersonasEvent.ShowMessage("Duplicated ${duplicated.displayName}"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to duplicate persona %s", persona.id)
                _events.send(PersonasEvent.ShowMessage("Failed to duplicate persona"))
            }
        }
    }

    fun requestDeletePersona(persona: Persona) {
        if (isProtectedBuiltIn(persona)) {
            pendingResetFlow.value = persona
        } else {
            pendingDeleteFlow.value = persona
        }
    }

    fun dismissDeleteDialog() {
        pendingDeleteFlow.value = null
    }

    fun confirmDeletePersona() {
        val target = pendingDeleteFlow.value ?: return
        pendingDeleteFlow.value = null
        if (isProtectedBuiltIn(target)) return

        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    if (target.isActive) {
                        val fallbackId = DefaultPersonas.MAXIM_ID
                        switchPersonaUseCase(fallbackId)
                    }
                    personaRepository.deleteById(target.id)
                }
                _events.send(PersonasEvent.ShowMessage("Deleted ${target.displayName}"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to delete persona %s", target.id)
                _events.send(PersonasEvent.ShowMessage("Failed to delete persona"))
            }
        }
    }

    fun requestResetPersona(persona: Persona) {
        if (isProtectedBuiltIn(persona)) {
            pendingResetFlow.value = persona
        }
    }

    fun dismissResetDialog() {
        pendingResetFlow.value = null
    }

    fun confirmResetPersona() {
        val target = pendingResetFlow.value ?: return
        pendingResetFlow.value = null
        val builtIn = DefaultPersonas.findById(target.id) ?: return

        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    val now = DateTimeUtil.nowEpochMillis()
                    val restored = builtIn.copy(
                        isActive = target.isActive,
                        updatedAt = now,
                    )
                    personaRepository.update(restored)
                    restored.instructions.forEach { personaRepository.saveInstruction(it) }
                }
                _events.send(PersonasEvent.ShowMessage("Reset ${builtIn.displayName} to defaults"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to reset persona %s", target.id)
                _events.send(PersonasEvent.ShowMessage("Failed to reset persona"))
            }
        }
    }

    fun setGirlfriendMode(enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            extraPreferences = current.extraPreferences +
                                (KEY_GIRLFRIEND_MODE to enabled.toString()),
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
                val status = if (enabled) "enabled" else "disabled"
                _events.send(PersonasEvent.ShowMessage("KELLY Girlfriend Mode $status"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update Girlfriend Mode")
                _events.send(PersonasEvent.ShowMessage("Unable to update mode"))
            }
        }
    }

    fun clearError() {
        errorFlow.value = null
    }

    companion object {
        const val KEY_GIRLFRIEND_MODE = "kelly_girlfriend_mode"
        const val NEW_PERSONA_ID = "new"

        fun isProtectedBuiltIn(persona: Persona): Boolean =
            persona.isDefault ||
                persona.id == DefaultPersonas.MAXIM_ID ||
                persona.id == DefaultPersonas.KELLY_ID
    }
}
