package com.maxim.jarvis.core.agent.persona

import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.SwitchPersonaUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonaManagerTest {

    private val kellyActive = DefaultPersonas.KELLY.copy(isActive = true)
    private val personaRepository = mockk<PersonaRepository>(relaxed = true) {
        every { observeActive() } returns flowOf(DefaultPersonas.MAXIM)
        coEvery { getPersonaWithInstructions(DefaultPersonas.KELLY_ID) } returns kellyActive
        coEvery { getById(DefaultPersonas.KELLY_ID) } returns kellyActive
    }
    private val settingsRepository = mockk<SettingsRepository>(relaxed = true)
    private val conversationRepository = mockk<ConversationRepository>(relaxed = true)
    private val switchPersonaUseCase = SwitchPersonaUseCase(
        personaRepository = personaRepository,
        settingsRepository = settingsRepository,
        conversationRepository = conversationRepository,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun `buildSystemPrompt includes AI transparency disclosure and companion guardrails`() {
        val manager = PersonaManager(personaRepository, switchPersonaUseCase, scope)
        val prompt = manager.buildSystemPrompt(
            persona = DefaultPersonas.KELLY,
            userProfile = UserProfile(preferredName = "Shahid", occupation = "Android Engineer"),
            memoryContext = "- [Preference] Prefers concise Kotlin examples",
            chatMode = ChatMode.General,
            girlfriendModeEnabled = true,
        )

        assertTrue(prompt.contains("KELLY"))
        assertTrue(prompt.contains(PersonaManager.AI_EXPRESSION_DISCLOSURE))
        assertTrue(prompt.contains("Companion Mode (Girlfriend Mode) Guidelines"))
        assertTrue(prompt.contains("Shahid"))
    }

    @Test
    fun `switchPersona updates activePersona state`() = runTest {
        val manager = PersonaManager(personaRepository, switchPersonaUseCase, scope)
        val result = manager.switchPersona(DefaultPersonas.KELLY_ID)

        assertTrue(result.isSuccess)
        assertEquals(DefaultPersonas.KELLY_ID, manager.activePersona.value.id)
    }
}
