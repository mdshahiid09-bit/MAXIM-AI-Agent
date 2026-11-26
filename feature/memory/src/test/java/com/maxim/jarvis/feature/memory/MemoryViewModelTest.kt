package com.maxim.jarvis.feature.memory

import com.maxim.jarvis.core.memory.MemoryManager
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemoryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private lateinit var memoriesFlow: MutableStateFlow<List<Memory>>
    private lateinit var settingsFlow: MutableStateFlow<AppSettings>
    private lateinit var personasFlow: MutableStateFlow<List<Persona>>
    private lateinit var memoryRepository: MemoryRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var personaRepository: PersonaRepository
    private lateinit var memoryManager: MemoryManager
    private lateinit var viewModel: MemoryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        val initialMemories = listOf(
            Memory(
                id = "m1",
                personaId = "persona_maxim_default",
                category = MemoryCategory.Preference,
                content = "Prefers Jetpack Compose with Material 3",
                source = MemorySource.User,
                importance = 9,
                tags = listOf("compose", "ui"),
                lastAccessedAt = 200L,
            ),
            Memory(
                id = "m2",
                personaId = null,
                category = MemoryCategory.Fact,
                content = "Works on MAXIM AI Android project",
                source = MemorySource.Conversation,
                importance = 7,
                tags = listOf("android"),
                lastAccessedAt = 100L,
            ),
        )
        memoriesFlow = MutableStateFlow(initialMemories)
        settingsFlow = MutableStateFlow(AppSettings(memoryEnabled = true))
        personasFlow = MutableStateFlow(
            listOf(
                Persona(id = "persona_maxim_default", name = "MAXIM", displayName = "MAXIM"),
                Persona(id = "persona_kelly_companion", name = "KELLY", displayName = "KELLY"),
            ),
        )

        memoryRepository = mockk(relaxed = true) {
            every { observeAll() } returns memoriesFlow
            coEvery { getById("m1") } returns initialMemories.first()
            coEvery { getRelevant(any(), any()) } returns emptyList()
        }
        settingsRepository = mockk(relaxed = true) {
            every { observeSettings() } returns settingsFlow
            coEvery { getSettings() } answers { settingsFlow.value }
            coEvery { updateSettings(any<(AppSettings) -> AppSettings>()) } coAnswers {
                val transform = firstArg<(AppSettings) -> AppSettings>()
                settingsFlow.value = transform(settingsFlow.value)
            }
        }
        personaRepository = mockk(relaxed = true) {
            every { observeAll() } returns personasFlow
        }

        memoryManager = MemoryManager(
            memoryRepository = memoryRepository,
            settingsRepository = settingsRepository,
            json = json,
            ioDispatcher = testDispatcher,
        )

        viewModel = MemoryViewModel(
            memoryRepository = memoryRepository,
            settingsRepository = settingsRepository,
            personaRepository = personaRepository,
            memoryManager = memoryManager,
            ioDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `toggling long-term and short-term memory updates settings state`() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect() }

        assertTrue(viewModel.uiState.value.longTermMemoryEnabled)
        assertTrue(viewModel.uiState.value.shortTermMemoryEnabled)

        viewModel.setLongTermMemoryEnabled(false)
        assertFalse(viewModel.uiState.value.longTermMemoryEnabled)

        viewModel.setShortTermMemoryEnabled(false)
        assertFalse(viewModel.uiState.value.shortTermMemoryEnabled)

        job.cancel()
    }

    @Test
    fun `search query and category tabs filter memories accurately`() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect() }

        assertEquals(2, viewModel.uiState.value.filteredMemories.size)

        viewModel.selectCategory(MemoryCategory.Preference)
        assertEquals(1, viewModel.uiState.value.filteredMemories.size)
        assertEquals("m1", viewModel.uiState.value.filteredMemories.first().id)

        viewModel.selectCategory(null)
        viewModel.updateSearchQuery("MAXIM")
        assertEquals(1, viewModel.uiState.value.filteredMemories.size)
        assertEquals("m2", viewModel.uiState.value.filteredMemories.first().id)

        job.cancel()
    }

    @Test
    fun `per-persona toggle updates extraPreferences for that persona`() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect() }

        viewModel.setPersonaMemoryEnabled("persona_kelly_companion", false)
        val kellyToggle = viewModel.uiState.value.personaToggles
            .first { it.personaId == "persona_kelly_companion" }
        assertFalse(kellyToggle.enabled)

        job.cancel()
    }

    @Test
    fun `saving manual memory and deleting memory delegate to manager and repository`() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect() }

        viewModel.saveManualMemory(
            existingId = null,
            content = "Likes dark navy themes",
            category = MemoryCategory.Preference,
            importance = 8,
            personaId = null,
            tags = listOf("theme"),
            isActive = true,
        )

        coVerify(exactly = 1) {
            memoryRepository.insert(
                match {
                    it.content == "Likes dark navy themes" &&
                        it.category == MemoryCategory.Preference &&
                        it.importance == 8
                },
            )
        }

        viewModel.deleteMemory("m1")
        coVerify(exactly = 1) { memoryRepository.deleteById("m1") }

        job.cancel()
    }

    @Test
    fun `export and import backup emit export event and import memories`() = runTest(testDispatcher) {
        val job = launch { viewModel.uiState.collect() }

        viewModel.exportBackupJson()
        val exportEvent = viewModel.events.first { it is MemoryEvent.ExportJsonReady }
            as MemoryEvent.ExportJsonReady
        assertTrue(exportEvent.json.contains("Prefers Jetpack Compose with Material 3"))

        viewModel.importBackupJson(exportEvent.json)
        coVerify(exactly = 1) { memoryRepository.insertAll(match { it.size == 2 }) }

        job.cancel()
    }
}
