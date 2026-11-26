package com.maxim.jarvis.core.memory

import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MemoryManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `when memoryEnabled is false new memories are not saved and existing memories remain preserved`() = runTest {
        val existingMemory = Memory(
            id = "mem-1",
            content = "User prefers Kotlin over Java",
            category = MemoryCategory.Preference,
            source = MemorySource.User,
            importance = 8,
        )
        val memoryRepository = mockk<MemoryRepository>(relaxed = true) {
            every { observeAll() } returns flowOf(listOf(existingMemory))
            every { search("Kotlin") } returns flowOf(listOf(existingMemory))
        }
        val settingsRepository = mockk<SettingsRepository>(relaxed = true) {
            coEvery { getSettings() } returns AppSettings(memoryEnabled = false)
        }

        val manager = MemoryManager(
            memoryRepository = memoryRepository,
            settingsRepository = settingsRepository,
            json = json,
            ioDispatcher = testDispatcher,
        )

        val saved = manager.saveMemory(
            content = "User lives in Austin",
            category = MemoryCategory.Personal,
        )

        assertNull(saved)
        coVerify(exactly = 0) { memoryRepository.insert(any()) }
        coVerify(exactly = 0) { memoryRepository.update(any()) }
        coVerify(exactly = 0) { memoryRepository.delete(any()) }
        coVerify(exactly = 0) { memoryRepository.deleteById(any()) }
        coVerify(exactly = 0) { memoryRepository.deleteAll() }

        val preserved = manager.searchMemories("Kotlin").first()
        assertEquals(1, preserved.size)
        assertEquals("mem-1", preserved.first().id)

        val exportedJson = manager.exportMemoriesJson()
        assertTrue(exportedJson.contains("User prefers Kotlin over Java"))
        assertTrue(manager.getRelevantMemories("Kotlin").isEmpty())
    }

    @Test
    fun `per-persona toggle blocks saving for disabled persona while allowing others`() = runTest {
        val memoryRepository = mockk<MemoryRepository>(relaxed = true) {
            coEvery { getRelevant(any(), any()) } returns emptyList()
        }
        val disabledKey = MemoryManager.personaMemoryPreferenceKey("persona-private")
        val settingsRepository = mockk<SettingsRepository>(relaxed = true) {
            coEvery { getSettings() } returns AppSettings(
                memoryEnabled = true,
                extraPreferences = mapOf(disabledKey to "false"),
            )
        }

        val manager = MemoryManager(
            memoryRepository = memoryRepository,
            settingsRepository = settingsRepository,
            json = json,
            ioDispatcher = testDispatcher,
        )

        val blocked = manager.saveMemory(
            content = "Secret note",
            personaId = "persona-private",
        )
        assertNull(blocked)

        val allowed = manager.saveMemory(
            content = "User likes dark theme",
            personaId = "persona-default",
            category = MemoryCategory.Preference,
        )
        assertNotNull(allowed)
        coVerify(exactly = 1) { memoryRepository.insert(match { it.personaId == "persona-default" }) }
    }

    @Test
    fun `export and import memories round trip works cleanly`() = runTest {
        val stored = Memory(
            id = "mem-42",
            personaId = "p1",
            category = MemoryCategory.Instruction,
            content = "Always format code blocks cleanly",
            source = MemorySource.User,
            importance = 9,
            tags = listOf("formatting", "code"),
        )
        val memoryRepository = mockk<MemoryRepository>(relaxed = true) {
            every { observeAll() } returns flowOf(listOf(stored))
        }
        val settingsRepository = mockk<SettingsRepository>(relaxed = true) {
            coEvery { getSettings() } returns AppSettings(memoryEnabled = true)
        }

        val manager = MemoryManager(
            memoryRepository = memoryRepository,
            settingsRepository = settingsRepository,
            json = json,
            ioDispatcher = testDispatcher,
        )

        val exported = manager.exportMemoriesJson()
        val importedCount = manager.importMemoriesJson(exported)

        assertEquals(1, importedCount)
        coVerify(exactly = 1) {
            memoryRepository.insertAll(match { list ->
                list.size == 1 &&
                    list.first().id == "mem-42" &&
                    list.first().category == MemoryCategory.Instruction
            })
        }
    }
}
