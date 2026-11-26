package com.maxim.jarvis.core.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity

/**
 * Room relation grouping a [PersonaEntity] with its modular [PersonaInstructionEntity] entries.
 */
data class PersonaWithInstructions(
    @Embedded
    val persona: PersonaEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "personaId",
    )
    val instructions: List<PersonaInstructionEntity>,
)
