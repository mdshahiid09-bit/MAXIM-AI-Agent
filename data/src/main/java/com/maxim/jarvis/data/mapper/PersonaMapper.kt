package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity
import com.maxim.jarvis.core.database.relation.PersonaWithInstructions
import com.maxim.jarvis.domain.model.EnergyLevel
import com.maxim.jarvis.domain.model.InstructionCategory
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.PersonaInstruction
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.VoiceConfig

fun PersonaInstructionEntity.toDomain(): PersonaInstruction = PersonaInstruction(
    id = id,
    personaId = personaId,
    title = title,
    instruction = instruction,
    category = InstructionCategory.fromStorageKey(category),
    priority = priority,
    isEnabled = isEnabled,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PersonaInstruction.toEntity(): PersonaInstructionEntity = PersonaInstructionEntity(
    id = id,
    personaId = personaId,
    title = title,
    instruction = instruction,
    category = category.storageKey,
    priority = priority,
    isEnabled = isEnabled,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PersonaEntity.toDomain(
    instructions: List<PersonaInstruction> = emptyList(),
): Persona = Persona(
    id = id,
    name = name,
    displayName = displayName,
    description = description,
    personality = personality,
    voiceId = voiceId,
    language = language,
    avatarPath = avatarPath,
    systemPrompt = systemPrompt,
    customInstructions = customInstructions,
    instructions = instructions,
    responseStyle = ResponseStyle.fromStorageKey(responseStyle),
    emotionIntensity = emotionIntensity,
    energyLevel = EnergyLevel.fromFloat(energyLevel),
    voiceConfig = VoiceConfig(
        voiceId = voiceId ?: VoiceConfig.DEFAULT_VOICE_ID,
        emotionIntensity = emotionIntensity,
        language = language,
    ).normalized(),
    isDefault = isDefault,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PersonaWithInstructions.toDomain(): Persona = persona.toDomain(
    instructions = instructions
        .sortedWith(compareByDescending<PersonaInstructionEntity> { it.priority }.thenBy { it.createdAt })
        .map { it.toDomain() },
)

fun Persona.toEntity(): PersonaEntity = PersonaEntity(
    id = id,
    name = name,
    displayName = displayName,
    description = description,
    personality = personality,
    voiceId = voiceId ?: voiceConfig.voiceId,
    language = language,
    avatarPath = avatarPath,
    systemPrompt = systemPrompt,
    customInstructions = customInstructions,
    responseStyle = responseStyle.storageKey,
    emotionIntensity = emotionIntensity,
    energyLevel = energyLevel.value,
    isDefault = isDefault,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
