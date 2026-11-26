package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Normalized AI model metadata returned by provider model discovery endpoints.
 */
@Serializable
data class ModelInfo(
    val id: String,
    val name: String = id,
    val description: String? = null,
    @SerialName("owned_by") val ownedBy: String? = null,
    val created: Long? = null,
    @SerialName("context_length") val contextLength: Int? = null,
    @SerialName("max_output_tokens") val maxOutputTokens: Int? = null,
    val pricing: ModelPricing? = null,
    val supportsStreaming: Boolean = true,
    val supportsToolCalls: Boolean = false,
    val supportsVision: Boolean = false,
    val supportsBidiLive: Boolean = false,
    val providerType: ProviderType? = null,
)

/**
 * Per-token or per-million pricing metadata when supplied by providers such as OpenRouter or Together AI.
 */
@Serializable
data class ModelPricing(
    val prompt: String? = null,
    val completion: String? = null,
    val input: Double? = null,
    val output: Double? = null,
    val image: String? = null,
    val request: String? = null,
)

/**
 * Standard OpenAI / OpenRouter / Groq / Anthropic `/models` response envelope.
 */
@Serializable
data class ModelListResponse(
    @SerialName("object") val objectType: String? = null,
    val data: List<RawModelDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
)

/**
 * Flexible DTO capturing model fields across OpenAI, OpenRouter, Mistral, Together AI, and Anthropic.
 */
@Serializable
data class RawModelDto(
    val id: String,
    val name: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val description: String? = null,
    @SerialName("owned_by") val ownedBy: String? = null,
    val created: Long? = null,
    @SerialName("context_length") val contextLength: Int? = null,
    @SerialName("max_context_length") val maxContextLength: Int? = null,
    @SerialName("max_tokens") val maxTokens: Int? = null,
    val pricing: ModelPricing? = null,
    @SerialName("top_provider") val topProvider: TopProviderDto? = null,
    val architecture: ModelArchitectureDto? = null,
    @SerialName("supported_parameters") val supportedParameters: List<String>? = null,
    val capabilities: MistralCapabilitiesDto? = null,
    val type: String? = null,
) {
    /**
     * Converts this provider-specific model DTO into a unified [ModelInfo].
     */
    fun toModelInfo(providerType: ProviderType): ModelInfo {
        val resolvedContext = contextLength
            ?: maxContextLength
            ?: topProvider?.contextLength
        val resolvedMaxOutput = maxTokens
            ?: topProvider?.maxCompletionTokens
        val resolvedVision = capabilities?.vision == true ||
            architecture?.inputModalities?.any { it.equals("image", ignoreCase = true) } == true ||
            architecture?.modality?.contains("image", ignoreCase = true) == true
        val resolvedToolCalls = capabilities?.functionCalling == true ||
            supportedParameters?.any { it == "tools" || it == "tool_choice" } == true

        return ModelInfo(
            id = id,
            name = displayName ?: name ?: id,
            description = description,
            ownedBy = ownedBy,
            created = created,
            contextLength = resolvedContext,
            maxOutputTokens = resolvedMaxOutput,
            pricing = pricing,
            supportsStreaming = true,
            supportsToolCalls = resolvedToolCalls,
            supportsVision = resolvedVision,
            providerType = providerType,
        )
    }
}

@Serializable
data class TopProviderDto(
    @SerialName("context_length") val contextLength: Int? = null,
    @SerialName("max_completion_tokens") val maxCompletionTokens: Int? = null,
    @SerialName("is_moderated") val isModerated: Boolean? = null,
)

@Serializable
data class ModelArchitectureDto(
    val modality: String? = null,
    @SerialName("input_modalities") val inputModalities: List<String>? = null,
    @SerialName("output_modalities") val outputModalities: List<String>? = null,
    val tokenizer: String? = null,
)

@Serializable
data class MistralCapabilitiesDto(
    @SerialName("completion_chat") val completionChat: Boolean? = null,
    @SerialName("function_calling") val functionCalling: Boolean? = null,
    val vision: Boolean? = null,
)

/**
 * Native Google Gemini `v1beta/models` list response.
 */
@Serializable
data class GeminiModelListResponse(
    val models: List<GeminiDiscoveryModelDto> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
data class GeminiDiscoveryModelDto(
    val name: String,
    val version: String? = null,
    val displayName: String? = null,
    val description: String? = null,
    val inputTokenLimit: Int? = null,
    val outputTokenLimit: Int? = null,
    val supportedGenerationMethods: List<String> = emptyList(),
) {
    fun toModelInfo(): ModelInfo {
        val cleanId = name.removePrefix("models/")
        val supportsChat = supportedGenerationMethods.any { it.equals("generateContent", ignoreCase = true) }
        val supportsSse = supportedGenerationMethods.any { it.equals("streamGenerateContent", ignoreCase = true) }
        val supportsBidi = supportedGenerationMethods.any { it.equals("bidiGenerateContent", ignoreCase = true) } ||
            cleanId.contains("live", ignoreCase = true)
        return ModelInfo(
            id = cleanId,
            name = displayName ?: cleanId,
            description = description,
            ownedBy = "google",
            contextLength = inputTokenLimit,
            maxOutputTokens = outputTokenLimit,
            supportsStreaming = supportsSse || supportsChat || supportsBidi,
            supportsToolCalls = supportsChat || supportsBidi,
            supportsVision = cleanId.contains("gemini", ignoreCase = true),
            supportsBidiLive = supportsBidi,
            providerType = ProviderType.GEMINI,
        )
    }
}
