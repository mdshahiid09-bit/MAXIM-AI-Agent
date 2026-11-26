package com.maxim.jarvis.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Single conversation message sent to or received from an AI provider.
 */
@Serializable
data class ChatMessage(
    val role: String, // user, assistant, system, tool
    val content: String? = null,
    val name: String? = null,
    @SerialName("tool_calls") val toolCalls: List<ToolCall>? = null,
    @SerialName("tool_call_id") val toolCallId: String? = null,
) {
    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
        const val ROLE_SYSTEM = "system"
        const val ROLE_TOOL = "tool"

        fun system(content: String): ChatMessage =
            ChatMessage(role = ROLE_SYSTEM, content = content)

        fun user(content: String, name: String? = null): ChatMessage =
            ChatMessage(role = ROLE_USER, content = content, name = name)

        fun assistant(
            content: String? = null,
            toolCalls: List<ToolCall>? = null,
        ): ChatMessage = ChatMessage(
            role = ROLE_ASSISTANT,
            content = content,
            toolCalls = toolCalls,
        )

        fun tool(
            toolCallId: String,
            content: String,
            name: String? = null,
        ): ChatMessage = ChatMessage(
            role = ROLE_TOOL,
            content = content,
            name = name,
            toolCallId = toolCallId,
        )
    }
}
