package com.maxim.jarvis.core.agent.tool

/**
 * Outcome returned by an [AgentTool] execution.
 */
data class ToolResult(
    val success: Boolean,
    val output: String,
    val error: String? = null,
    val metadata: Map<String, String> = emptyMap(),
) {
    companion object {
        fun ok(output: String, metadata: Map<String, String> = emptyMap()): ToolResult =
            ToolResult(success = true, output = output, error = null, metadata = metadata)

        fun fail(error: String, output: String = error): ToolResult =
            ToolResult(success = false, output = output, error = error)
    }
}
