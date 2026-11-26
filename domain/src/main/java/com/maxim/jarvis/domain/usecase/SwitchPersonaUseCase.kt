package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Clock
import javax.inject.Inject

/**
 * Switches the active AI [Persona], synchronizes voice/settings defaults, and optionally
 * binds the selected persona to an open conversation thread.
 */
class SwitchPersonaUseCase @Inject constructor(
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val conversationRepository: ConversationRepository,
) {

    /**
     * Observes the currently active persona stream.
     */
    fun observeActivePersona(): Flow<Persona?> = personaRepository.observeActive()

    /**
     * Activates the persona identified by [personaId] and propagates its voice and
     * identity preferences to persistent settings and optionally to [conversationId].
     */
    suspend operator fun invoke(
        personaId: String,
        conversationId: String? = null,
    ): Result<Persona> = try {
        require(personaId.isNotBlank()) { "personaId must not be blank" }

        val target = personaRepository.getPersonaWithInstructions(personaId)
            ?: personaRepository.getById(personaId)
            ?: return Result.failure(NoSuchElementException("Persona not found: $personaId"))

        val nowMs = Clock.System.now().toEpochMilliseconds()
        personaRepository.setActivePersona(id = target.id, updatedAt = nowMs)

        settingsRepository.updateSettings { current ->
            current.copy(
                activePersonaId = target.id,
                speechPitch = target.voiceConfig.pitch,
                speechRate = target.voiceConfig.speed,
                voiceVolume = target.voiceConfig.volume,
                emotionIntensity = target.emotionIntensity,
                updatedAt = nowMs,
            )
        }

        if (!conversationId.isNullOrBlank()) {
            conversationRepository.getById(conversationId)?.let { conversation ->
                conversationRepository.update(
                    conversation.copy(
                        personaId = target.id,
                        updatedAt = nowMs,
                    ),
                )
            }
        }

        val refreshed = personaRepository.getPersonaWithInstructions(target.id)
            ?: target.copy(isActive = true, updatedAt = nowMs)
        Result.success(refreshed.copy(isActive = true))
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }
}
