package com.maxim.jarvis.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Room entity representing an external service, webhook, or tool integration.
 * Sensitive credentials remain in secure keystore storage referenced via [credentialKeyAlias].
 */
@Entity(
    tableName = "integrations",
    indices = [
        Index(value = ["type"]),
        Index(value = ["isEnabled"]),
        Index(value = ["isConnected"]),
    ],
)
data class IntegrationEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String,
    val description: String = "",
    val endpointUrl: String? = null,
    val authType: String = AUTH_NONE,
    val credentialKeyAlias: String? = null,
    val configJson: String = "{}",
    val capabilitiesJson: String = "[]",
    val isEnabled: Boolean = false,
    val isConnected: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val AUTH_NONE = "none"
        const val AUTH_BEARER = "bearer"
        const val AUTH_API_KEY = "api_key"
        const val AUTH_OAUTH2 = "oauth2"
        const val AUTH_BASIC = "basic"
    }
}
