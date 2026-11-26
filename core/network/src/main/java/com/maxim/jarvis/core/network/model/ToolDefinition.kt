package com.maxim.jarvis.core.network.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Tool/function calling specification passed to chat completion endpoints.
 */
@Serializable
data class ToolDefinition(
    val type: String = TYPE_FUNCTION,
    val function: FunctionDefinition,
) {
    companion object {
        const val TYPE_FUNCTION = "function"

        /**
         * Builds a function-type [ToolDefinition] from typed [ToolParameters].
         */
        fun function(
            name: String,
            description: String? = null,
            parameters: ToolParameters = ToolParameters(),
            strict: Boolean? = null,
        ): ToolDefinition = ToolDefinition(
            type = TYPE_FUNCTION,
            function = FunctionDefinition(
                name = name,
                description = description,
                parameters = parameters.toJsonObject(),
                strict = strict,
            ),
        )
    }
}

/**
 * Function signature and JSON Schema parameters for tool calling.
 */
@Serializable
data class FunctionDefinition(
    val name: String,
    val description: String? = null,
    val parameters: JsonObject? = null,
    val strict: Boolean? = null,
)

/**
 * Ergonomic builder model for top-level JSON Schema object parameters of a tool function.
 */
@Serializable
data class ToolParameters(
    val type: String = "object",
    val properties: Map<String, PropertySchema> = emptyMap(),
    val required: List<String> = emptyList(),
    val additionalProperties: Boolean? = null,
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("type", type)
        putJsonObject("properties") {
            properties.forEach { (key, schema) ->
                put(key, schema.toJsonObject())
            }
        }
        if (required.isNotEmpty()) {
            putJsonArray("required") {
                required.forEach { add(JsonPrimitive(it)) }
            }
        }
        additionalProperties?.let { put("additionalProperties", it) }
    }
}

/**
 * JSON Schema property descriptor used inside [ToolParameters].
 */
@Serializable
data class PropertySchema(
    val type: String,
    val description: String? = null,
    val enum: List<String>? = null,
    val items: PropertySchema? = null,
    val default: JsonElement? = null,
) {
    fun toJsonObject(): JsonObject = buildJsonObject {
        put("type", type)
        description?.let { put("description", it) }
        enum?.let { values ->
            putJsonArray("enum") {
                values.forEach { add(JsonPrimitive(it)) }
            }
        }
        items?.let { put("items", it.toJsonObject()) }
        default?.let { put("default", it) }
    }
}
