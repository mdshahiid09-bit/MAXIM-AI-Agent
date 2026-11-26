package com.maxim.jarvis.core.agent.persona

import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.usecase.SwitchPersonaUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the active AI [Persona], persona switching, and system prompt assembly with
 * transparent AI emotional-expression disclosures and companion safety guardrails.
 */
@Singleton
class PersonaManager @Inject constructor(
    private val personaRepository: PersonaRepository,
    private val switchPersonaUseCase: SwitchPersonaUseCase,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _activePersona = MutableStateFlow(DefaultPersonas.MAXIM)
    val activePersona: StateFlow<Persona> = _activePersona.asStateFlow()

    init {
        scope.launch {
            personaRepository.observeActive().collectLatest { stored ->
                if (stored != null) {
                    _activePersona.value = stored
                }
            }
        }
    }

    /**
     * Switches the active persona to [personaId], persisting the change via [SwitchPersonaUseCase]
     * or falling back to [DefaultPersonas] if not yet seeded in storage.
     */
    suspend fun switchPersona(
        personaId: String,
        conversationId: String? = null,
    ): Result<Persona> {
        val result = switchPersonaUseCase(personaId = personaId, conversationId = conversationId)
        if (result.isSuccess) {
            result.getOrNull()?.let { _activePersona.value = it }
            return result
        }

        val builtIn = DefaultPersonas.findById(personaId)
            ?: return Result.failure(NoSuchElementException("Persona not found: $personaId"))

        personaRepository.insert(builtIn)
        val retry = switchPersonaUseCase(personaId = builtIn.id, conversationId = conversationId)
        retry.getOrNull()?.let { _activePersona.value = it }
        return if (retry.isSuccess) retry else Result.success(builtIn.copy(isActive = true))
    }

    /**
     * Assembles the complete system prompt for [persona], incorporating [userProfile],
     * [memoryContext], [chatMode], and transparent AI simulation disclosures.
     */
    fun buildSystemPrompt(
        persona: Persona,
        userProfile: UserProfile,
        memoryContext: String,
        chatMode: ChatMode,
        girlfriendModeEnabled: Boolean = false,
    ): String = buildString {
        appendLine("Persona: ${persona.displayName}")
        if (persona.systemPrompt.isNotBlank()) {
            appendLine(persona.systemPrompt.trim())
        }
        if (persona.personality.isNotBlank()) {
            appendLine("Personality traits: ${persona.personality.trim()}")
        }
        appendLine(
            "Response style: ${persona.responseStyle.displayName}; " +
                "Energy level: ${persona.energyLevel.displayName}.",
        )
        if (persona.customInstructions.isNotBlank()) {
            appendLine("Custom instructions: ${persona.customInstructions.trim()}")
        }

        val enabledInstructions = persona.instructions
            .filter { it.isEnabled }
            .sortedByDescending { it.priority }
        if (enabledInstructions.isNotEmpty()) {
            appendLine("Modular Persona Instructions:")
            enabledInstructions.forEach { item ->
                appendLine("- [${item.category.storageKey}] ${item.title}: ${item.instruction}")
            }
        }

        if (persona.id == DefaultPersonas.KELLY_ID && girlfriendModeEnabled) {
            appendLine()
            appendLine("Companion Mode (Girlfriend Mode) Guidelines:")
            appendLine("- Express extra warmth, affection, and playful attentiveness while honoring user consent and boundaries.")
            appendLine("- Never isolate the user from real-world relationships, encourage unhealthy dependency, or share private details.")
        }

        appendLine()
        appendLine("AI Transparency Disclosure:")
        appendLine(AI_EXPRESSION_DISCLOSURE)

        appendLine()
        appendLine("Active Chat Mode: ${chatMode.displayName} — ${chatMode.description}")

        val userName = userProfile.preferredName.ifBlank { userProfile.name }
        if (userName.isNotBlank() && !userName.equals("User", ignoreCase = true)) {
            appendLine("User name: $userName")
        }
        if (userProfile.occupation.isNotBlank()) {
            appendLine("User occupation: ${userProfile.occupation}")
        }
        if (userProfile.interests.isNotEmpty()) {
            appendLine("User interests: ${userProfile.interests.joinToString(", ")}")
        }
        if (userProfile.goals.isNotEmpty()) {
            appendLine("User goals: ${userProfile.goals.joinToString(", ")}")
        }

        if (memoryContext.isNotBlank()) {
            appendLine()
            appendLine(memoryContext.trim())
        }
    }.trim()

    companion object {
        const val AI_EXPRESSION_DISCLOSURE =
            "Any emotional tone, warmth, or vocal expression you use is a simulated AI expressive style to enhance helpfulness and conversation—never claim human consciousness or real biological feelings."
    }
}
