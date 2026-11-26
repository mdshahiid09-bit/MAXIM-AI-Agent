package com.maxim.jarvis.domain.model

import kotlinx.datetime.Clock
import java.util.UUID

/**
 * Mechanism that initiates an [AutomationRoutine].
 */
enum class TriggerType(
    val storageKey: String,
    val displayName: String,
) {
    Time("time", "Scheduled Time"),
    Command("command", "Voice / Text Command"),
    Event("event", "System Event");

    companion object {
        fun fromStorageKey(key: String?): TriggerType =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: Command
    }
}

/**
 * Single executable step inside an [AutomationRoutine] pipeline.
 */
data class AutomationAction(
    val id: String = UUID.randomUUID().toString(),
    val type: String,
    val parameters: Map<String, String> = emptyMap(),
)

/**
 * Domain model describing a user-defined automation routine with triggers, conditions, and actions.
 */
data class AutomationRoutine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val isEnabled: Boolean = true,
    val triggerType: TriggerType,
    val triggerConfig: Map<String, String> = emptyMap(),
    val actions: List<AutomationAction> = emptyList(),
    val conditions: Map<String, String> = emptyMap(),
    val lastRunAt: Long? = null,
    val runCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = Clock.System.now().toEpochMilliseconds(),
)
