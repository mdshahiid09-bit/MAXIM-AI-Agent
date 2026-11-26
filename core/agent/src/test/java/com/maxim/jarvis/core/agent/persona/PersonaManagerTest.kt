package com.maxim.jarvis.core.agent.persona

import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.repository.PersonaRepository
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

    private val personaRepository = mockk<PersonaRepository>(relaxed = true) {
        every { observeActive() } returns flowOf(DefaultPersonas.MAXIM)
    }
    private val switchPersonaUseCase = mockk<SwitchPersonaUseCase>()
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
        coEvery { switchPersonaUseCase.invoke(DefaultPersonas.KELLY_ID, null) } returns
            Result.success(DefaultPersonas.KELLY.copy(isActive = true))

        val manager = PersonaManager(personaRepository, switchPersonaUseCase, scope)
        val result = manager.switchPersona(DefaultPersonas.KELLY_ID)

        assertTrue(result.isSuccess)
        assertEquals(DefaultPersonas.KELLY_ID, manager.activePersona.value.id)
    }
}
