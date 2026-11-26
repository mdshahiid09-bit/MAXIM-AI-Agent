package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity defining an AI assistant persona, voice profile, and prompt configuration.
 */
@Entity(
    tableName = "personas",
    indices = [
        Index(value = ["name"]),
        Index(value = ["isDefault"]),
        Index(value = ["isActive"]),
    ],
)
data class PersonaEntity(
    @PrimaryKey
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
    val responseStyle: String = STYLE_BALANCED,
    val emotionIntensity: Float = 0.5f,
    val energyLevel: Float = 0.5f,
    val isDefault: Boolean = false,
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val STYLE_CONCISE = "concise"
        const val STYLE_BALANCED = "balanced"
        const val STYLE_DETAILED = "detailed"
        const val STYLE_TECHNICAL = "technical"
        const val STYLE_CONVERSATIONAL = "conversational"
    }
}
