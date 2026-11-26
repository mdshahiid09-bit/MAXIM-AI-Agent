package com.maxim.jarvis.feature.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.memory.MemoryManager
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.repository.MemoryRepository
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

data class PersonaMemoryToggle(
    val personaId: String,
    val displayName: String,
    val enabled: Boolean,
)

data class MemoryUiState(
    val isLoading: Boolean = true,
    val longTermMemoryEnabled: Boolean = true,
    val shortTermMemoryEnabled: Boolean = true,
    val personaToggles: List<PersonaMemoryToggle> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: MemoryCategory? = null,
    val allMemories: List<Memory> = emptyList(),
    val filteredMemories: List<Memory> = emptyList(),
    val personas: List<Persona> = emptyList(),
    val editingMemory: Memory? = null,
    val isAddingMemory: Boolean = false,
    val pendingClearCategory: MemoryCategory? = null,
    val exportedJsonPreview: String? = null,
    val errorMessage: String? = null,
)

sealed interface MemoryEvent {
    data class ShowMessage(val message: String) : MemoryEvent
    data class ExportJsonReady(val json: String) : MemoryEvent
}

@HiltViewModel
class MemoryViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val settingsRepository: SettingsRepository,
    private val personaRepository: PersonaRepository,
    private val memoryManager: MemoryManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<MemoryCategory?>(null)
    private val editingMemoryFlow = MutableStateFlow<Memory?>(null)
    private val isAddingMemoryFlow = MutableStateFlow(false)
    private val pendingClearCategoryFlow = MutableStateFlow<MemoryCategory?>(null)
    private val exportedJsonPreviewFlow = MutableStateFlow<String?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    private val _events = Channel<MemoryEvent>(Channel.BUFFERED)
    val events: Flow<MemoryEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<MemoryUiState> = combine(
        memoryRepository.observeAll(),
        settingsRepository.observeSettings(),
        personaRepository.observeAll(),
        searchQueryFlow,
        selectedCategoryFlow,
    ) { memories, settings, personas, query, category ->
        val trimmedQuery = query.trim()
        val filtered = memories
            .asSequence()
            .filter { category == null || it.category == category }
            .filter { memory ->
                trimmedQuery.isEmpty() ||
                    memory.content.contains(trimmedQuery, ignoreCase = true) ||
                    memory.tags.any { tag -> tag.contains(trimmedQuery, ignoreCase = true) }
            }
            .sortedByDescending { it.lastAccessedAt }
            .toList()

        val toggles = personas.map { persona ->
            val key = MemoryManager.personaMemoryPreferenceKey(persona.id)
            val enabled = settings.extraPreferences[key]?.toBooleanStrictOrNull() ?: true
            PersonaMemoryToggle(
                personaId = persona.id,
                displayName = persona.displayName,
                enabled = enabled,
            )
        }

        val shortTermEnabled = settings.extraPreferences[KEY_SHORT_TERM_MEMORY]
            ?.toBooleanStrictOrNull() ?: true

        MemoryUiState(
            isLoading = false,
            longTermMemoryEnabled = settings.memoryEnabled,
            shortTermMemoryEnabled = shortTermEnabled,
            personaToggles = toggles,
            searchQuery = query,
            selectedCategory = category,
            allMemories = memories,
            filteredMemories = filtered,
            personas = personas,
        )
    }.combine(editingMemoryFlow) { state, editing ->
        state.copy(editingMemory = editing)
    }.combine(isAddingMemoryFlow) { state, isAdding ->
        state.copy(isAddingMemory = isAdding)
    }.combine(pendingClearCategoryFlow) { state, clearCat ->
        state.copy(pendingClearCategory = clearCat)
    }.combine(exportedJsonPreviewFlow) { state, jsonPreview ->
        state.copy(exportedJsonPreview = jsonPreview)
    }.combine(errorFlow) { state, error ->
        state.copy(errorMessage = error)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MemoryUiState(),
    )

    fun setLongTermMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            memoryEnabled = enabled,
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
                _events.send(
                    MemoryEvent.ShowMessage(
                        if (enabled) "Long-term memory enabled" else "Long-term memory paused (existing items preserved)",
                    ),
                )
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update long-term memory setting")
                _events.send(MemoryEvent.ShowMessage("Unable to update memory setting"))
            }
        }
    }

    fun setShortTermMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    settingsRepository.updateSettings { current ->
                        current.copy(
                            extraPreferences = current.extraPreferences +
                                (KEY_SHORT_TERM_MEMORY to enabled.toString()),
                            updatedAt = DateTimeUtil.nowEpochMillis(),
                        )
                    }
                }
                _events.send(
                    MemoryEvent.ShowMessage(
                        if (enabled) "Short-term conversation memory enabled" else "Short-term conversation memory disabled",
                    ),
                )
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update short-term memory setting")
                _events.send(MemoryEvent.ShowMessage("Unable to update short-term memory setting"))
            }
        }
    }

    fun setPersonaMemoryEnabled(personaId: String, enabled: Boolean) {
        viewModelScope.launch {
            try {
                memoryManager.setPersonaMemoryEnabled(personaId = personaId, enabled = enabled)
            } catch (t: Throwable) {
                Timber.e(t, "Failed to update per-persona memory for %s", personaId)
                _events.send(MemoryEvent.ShowMessage("Unable to update persona memory setting"))
            }
        }
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun selectCategory(category: MemoryCategory?) {
        selectedCategoryFlow.value = category
    }

    fun openAddMemoryDialog() {
        editingMemoryFlow.value = null
        isAddingMemoryFlow.value = true
    }

    fun openEditMemoryDialog(memory: Memory) {
        isAddingMemoryFlow.value = false
        editingMemoryFlow.value = memory
    }

    fun dismissMemoryDialog() {
        isAddingMemoryFlow.value = false
        editingMemoryFlow.value = null
    }

    fun saveManualMemory(
        existingId: String?,
        content: String,
        category: MemoryCategory,
        importance: Int,
        personaId: String?,
        tags: List<String>,
        isActive: Boolean,
    ) {
        val trimmedContent = content.trim()
        if (trimmedContent.isEmpty()) return

        viewModelScope.launch {
            try {
                withContext(ioDispatcher) {
                    val now = DateTimeUtil.nowEpochMillis()
                    val existing = if (existingId != null) memoryRepository.getById(existingId) else null
                    if (existing != null) {
                        memoryRepository.update(
                            existing.copy(
                                content = trimmedContent,
                                category = category,
                                importance = importance.coerceIn(1, 10),
                                personaId = personaId,
                                tags = tags,
                                isActive = isActive,
                                lastAccessedAt = now,
                            ),
                        )
                    } else {
                        val saved = memoryManager.saveMemory(
                            content = trimmedContent,
                            personaId = personaId,
                            category = category,
                            source = MemorySource.User,
                            importance = importance.coerceIn(1, 10),
                            tags = tags,
                        )
                        if (saved == null) {
                            memoryRepository.insert(
                                Memory(
                                    personaId = personaId,
                                    category = category,
                                    content = trimmedContent,
                                    source = MemorySource.User,
                                    importance = importance.coerceIn(1, 10),
                                    createdAt = now,
                                    lastAccessedAt = now,
                                    isActive = isActive,
                                    tags = tags,
                                ),
                            )
                        }
                    }
                }
                dismissMemoryDialog()
                _events.send(
                    MemoryEvent.ShowMessage(if (existingId != null) "Memory updated" else "Memory saved"),
                )
            } catch (t: Throwable) {
                Timber.e(t, "Failed to save memory")
                _events.send(MemoryEvent.ShowMessage("Failed to save memory"))
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            try {
                memoryManager.deleteMemory(memoryId)
                _events.send(MemoryEvent.ShowMessage("Memory deleted"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to delete memory %s", memoryId)
                _events.send(MemoryEvent.ShowMessage("Failed to delete memory"))
            }
        }
    }

    fun requestClearCategory(category: MemoryCategory) {
        pendingClearCategoryFlow.value = category
    }

    fun dismissClearCategoryDialog() {
        pendingClearCategoryFlow.value = null
    }

    fun confirmClearCategory() {
        val category = pendingClearCategoryFlow.value ?: return
        pendingClearCategoryFlow.value = null

        viewModelScope.launch {
            try {
                val deletedCount = withContext(ioDispatcher) {
                    val toDelete = uiState.value.allMemories.filter { it.category == category }
                    toDelete.forEach { memoryRepository.deleteById(it.id) }
                    toDelete.size
                }
                _events.send(
                    MemoryEvent.ShowMessage("Cleared $deletedCount ${category.displayName} memories"),
                )
            } catch (t: Throwable) {
                Timber.e(t, "Failed to clear category %s", category)
                _events.send(MemoryEvent.ShowMessage("Failed to clear category"))
            }
        }
    }

    fun exportBackupJson() {
        viewModelScope.launch {
            try {
                val json = memoryManager.exportMemoriesJson()
                exportedJsonPreviewFlow.value = json
                _events.send(MemoryEvent.ExportJsonReady(json))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to export memories")
                _events.send(MemoryEvent.ShowMessage("Failed to export memory backup"))
            }
        }
    }

    fun dismissExportPreview() {
        exportedJsonPreviewFlow.value = null
    }

    fun importBackupJson(jsonString: String) {
        if (jsonString.isBlank()) {
            viewModelScope.launch {
                _events.send(MemoryEvent.ShowMessage("Backup JSON is empty"))
            }
            return
        }
        viewModelScope.launch {
            try {
                val count = memoryManager.importMemoriesJson(jsonString)
                _events.send(MemoryEvent.ShowMessage("Imported $count memories"))
            } catch (t: Throwable) {
                Timber.e(t, "Failed to import memories JSON")
                _events.send(MemoryEvent.ShowMessage("Invalid memory backup JSON"))
            }
        }
    }

    fun clearError() {
        errorFlow.value = null
    }

    companion object {
        const val KEY_SHORT_TERM_MEMORY = "short_term_memory_enabled"
    }
}
