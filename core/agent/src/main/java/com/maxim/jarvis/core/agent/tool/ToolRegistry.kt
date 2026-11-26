package com.maxim.jarvis.core.agent.tool

import com.maxim.jarvis.core.agent.tool.builtin.AccessibilityTool
import com.maxim.jarvis.core.agent.tool.builtin.AppLaunchTool
import com.maxim.jarvis.core.agent.tool.builtin.ClipboardTool
import com.maxim.jarvis.core.agent.tool.builtin.DeviceControlTool
import com.maxim.jarvis.core.agent.tool.builtin.FileOperationTool
import com.maxim.jarvis.core.agent.tool.builtin.ReminderTool
import com.maxim.jarvis.core.agent.tool.builtin.SystemInfoTool
import com.maxim.jarvis.core.agent.tool.builtin.WebSearchTool
import com.maxim.jarvis.domain.repository.AiToolDefinition
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central registry of built-in and dynamically registered [AgentTool] instances.
 */
@Singleton
class ToolRegistry @Inject constructor(
    appLaunchTool: AppLaunchTool,
    deviceControlTool: DeviceControlTool,
    webSearchTool: WebSearchTool,
    reminderTool: ReminderTool,
    fileOperationTool: FileOperationTool,
    systemInfoTool: SystemInfoTool,
    clipboardTool: ClipboardTool,
    accessibilityTool: AccessibilityTool,
) {
    private val tools = linkedMapOf<String, AgentTool>()

    init {
        registerAll(
            listOf(
                appLaunchTool,
                deviceControlTool,
                webSearchTool,
                reminderTool,
                fileOperationTool,
                systemInfoTool,
                clipboardTool,
                accessibilityTool,
            ),
        )
    }

    fun register(tool: AgentTool) {
        synchronized(tools) {
            tools[tool.name] = tool
        }
    }

    fun registerAll(items: Iterable<AgentTool>) {
        synchronized(tools) {
            items.forEach { tools[it.name] = it }
        }
    }

    fun getTool(name: String): AgentTool? = synchronized(tools) { tools[name] }

    fun allTools(): List<AgentTool> = synchronized(tools) { tools.values.toList() }

    fun toAiToolDefinitions(): List<AiToolDefinition> =
        allTools().map { it.toAiToolDefinition() }

    suspend fun executeTool(name: String, argumentsJson: String): ToolResult {
        val tool = getTool(name)
            ?: return ToolResult.fail("Tool '$name' is not registered.")
        return try {
            tool.execute(argumentsJson)
        } catch (t: Throwable) {
            ToolResult.fail("Tool '$name' threw an error: ${t.message ?: "Unknown error"}")
        }
    }
}
