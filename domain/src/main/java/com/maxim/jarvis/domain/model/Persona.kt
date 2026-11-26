package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Expressive energy tier for an AI persona's tone and pacing.
 */
enum class EnergyLevel(
    val value: Float,
    val displayName: String,
) {
    Low(value = 0.25f, displayName = "Calm & Measured"),
    Moderate(value = 0.50f, displayName = "Balanced"),
    High(value = 0.75f, displayName = "Engaged & Proactive"),
    Dynamic(value = 0.95f, displayName = "High Energy");

    companion object {
        fun fromFloat(level: Float): EnergyLevel = when {
            level < 0.375f -> Low
            level < 0.625f -> Moderate
            level < 0.85f -> High
            else -> Dynamic
        }

        fun fromName(name: String?): EnergyLevel =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: Moderate
    }
}

/**
 * Preferred output verbosity and tone style for a persona.
 */
enum class ResponseStyle(val storageKey: String, val displayName: String) {
    Concise("concise", "Concise"),
    Balanced("balanced", "Balanced"),
    Detailed("detailed", "Detailed"),
    Technical("technical", "Technical"),
    Conversational("conversational", "Conversational");

    companion object {
        fun fromStorageKey(key: String?): ResponseStyle =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Balanced
    }
}

/**
 * Classification for modular persona instructions.
 */
enum class InstructionCategory(val storageKey: String) {
    Behavior("behavior"),
    Tone("tone"),
    Constraint("constraint"),
    Knowledge("knowledge"),
    Format("format");

    companion object {
        fun fromStorageKey(key: String?): InstructionCategory =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Behavior
    }
}

/**
 * Modular prioritized system instruction attached to a [Persona].
 */
data class PersonaInstruction(
    val id: String = UUID.randomUUID().toString(),
    val personaId: String,
    val title: String,
    val instruction: String,
    val category: InstructionCategory = InstructionCategory.Behavior,
    val priority: Int = 0,
    val isEnabled: Boolean = true,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val updatedAt: Long = createdAt,
)

/**
 * Domain model defining an AI persona, voice configuration, personality traits, and system prompt.
 */
data class Persona(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val displayName: String,
    val description: String = "",
    val personality: String = "",
    val voiceId: String? = null,
    val language: String = "en",
    val avatarPath: String? = null,
    val systemPrompt: String = "",
    val customInstructions: String = "",
    val instructions: List<PersonaInstruction> = emptyList(),
    val responseStyle: ResponseStyle = ResponseStyle.Balanced,
    val emotionIntensity: Float = 0.5f,
    val energyLevel: EnergyLevel = EnergyLevel.Moderate,
    val voiceConfig: VoiceConfig = VoiceConfig(
        voiceId = voiceId ?: VoiceConfig.DEFAULT_VOICE_ID,
        emotionIntensity = emotionIntensity,
        language = language,
    ),
    val isDefault: Boolean = false,
    val isActive: Boolean = false,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
    val updatedAt: Long = createdAt,
)
