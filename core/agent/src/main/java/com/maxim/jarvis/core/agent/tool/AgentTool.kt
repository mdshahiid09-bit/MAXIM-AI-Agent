package com.maxim.jarvis.core.agent.tool

import com.maxim.jarvis.domain.repository.AiToolDefinition
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Safety classification for autonomous agent tool invocations.
 */
enum class ToolRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL,
}

/**
 * Contract for executable tools available to the MAXIM agent orchestrator.
 */
interface AgentTool {
    val name: String
    val description: String
    val parametersSchemaJson: String
    val riskLevel: ToolRiskLevel

    suspend fun execute(argumentsJson: String): ToolResult

    fun toAiToolDefinition(): AiToolDefinition = AiToolDefinition(
        name = name,
        description = description,
        parametersSchemaJson = parametersSchemaJson,
    )
}

/**
 * Lightweight JSON argument extraction helpers for [AgentTool] implementations.
 */
internal object ToolArgsParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseObject(argumentsJson: String): JsonObject? = try {
        if (argumentsJson.isBlank()) null else json.parseToJsonElement(argumentsJson).jsonObject
    } catch (_: Throwable) {
        null
    }

    fun JsonObject?.string(key: String): String? =
        this?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    fun JsonObject?.int(key: String): Int? =
        this?.get(key)?.jsonPrimitive?.intOrNull

    fun JsonObject?.long(key: String): Long? =
        this?.get(key)?.jsonPrimitive?.longOrNull

    fun JsonObject?.float(key: String): Float? =
        this?.get(key)?.jsonPrimitive?.floatOrNull

    fun JsonObject?.bool(key: String): Boolean? =
        this?.get(key)?.jsonPrimitive?.booleanOrNull
}
