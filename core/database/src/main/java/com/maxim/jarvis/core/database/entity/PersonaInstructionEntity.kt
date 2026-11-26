package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity storing modular, prioritized system instructions attached to a [PersonaEntity].
 */
@Entity(
    tableName = "persona_instructions",
    indices = [
        Index(value = ["personaId"]),
        Index(value = ["priority"]),
        Index(value = ["isEnabled"]),
    ],
)
data class PersonaInstructionEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val personaId: String,
    val title: String,
    val instruction: String,
    val category: String = CATEGORY_BEHAVIOR,
    val priority: Int = 0,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CATEGORY_BEHAVIOR = "behavior"
        const val CATEGORY_TONE = "tone"
        const val CATEGORY_CONSTRAINT = "constraint"
        const val CATEGORY_KNOWLEDGE = "knowledge"
        const val CATEGORY_FORMAT = "format"
    }
}
