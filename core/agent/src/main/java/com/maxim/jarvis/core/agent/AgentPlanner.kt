package com.maxim.jarvis.core.agent

import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolRegistry
import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Structured understanding and tool-selection plan produced by [AgentPlanner].
 */
data class AgentPlan(
    val goal: String,
    val agentType: AgentType,
    val candidateTools: List<AgentTool>,
    val steps: List<TaskStep>,
)

/**
 * Analyzes user goals, classifies the optimal [AgentType], selects candidate tools from
 * [ToolRegistry], and generates deterministic fallback plans when offline or pre-LLM.
 */
@Singleton
class AgentPlanner @Inject constructor(
    private val toolRegistry: ToolRegistry,
) {

    fun classifyAgentType(goal: String): AgentType {
        val normalized = goal.trim().lowercase(Locale.ROOT)
        return when {
            containsAny(normalized, "search", "research", "look up", "wikipedia", "web", "summarize url") ->
                AgentType.Research
            containsAny(normalized, "code", "kotlin", "bug", "refactor", "compile", "debug", "algorithm") ->
                AgentType.Coding
            containsAny(normalized, "flashlight", "torch", "volume", "battery", "wifi", "bluetooth", "open ", "launch ") ->
                AgentType.DeviceControl
            containsAny(normalized, "file", "folder", "read ", "write ", "delete ", "workspace") ->
                AgentType.FileManager
            containsAny(normalized, "remind", "schedule", "routine", "automate", "tap", "swipe", "scroll") ->
                AgentType.Automation
            else -> AgentType.General
        }
    }

    fun selectCandidateTools(goal: String, agentType: AgentType): List<AgentTool> {
        val normalized = goal.trim().lowercase(Locale.ROOT)
        val all = toolRegistry.allTools()
        val matched = all.filter { tool ->
            when (tool.name) {
                "web_search" -> agentType == AgentType.Research ||
                    containsAny(normalized, "search", "web", "wiki", "http", "url", "news")
                "launch_app" -> containsAny(normalized, "open", "launch", "start app")
                "device_control" -> agentType == AgentType.DeviceControl ||
                    containsAny(normalized, "flashlight", "torch", "volume", "battery", "network", "wifi", "settings")
                "schedule_reminder" -> containsAny(normalized, "remind", "alarm", "schedule")
                "file_operation" -> agentType == AgentType.FileManager ||
                    containsAny(normalized, "file", "workspace", "save", "read", "write", "delete")
                "system_info" -> containsAny(normalized, "system", "ram", "storage", "device info", "android version")
                "clipboard" -> containsAny(normalized, "clipboard", "copy", "paste")
                "accessibility_ui" -> containsAny(normalized, "screen", "tap", "click", "swipe", "scroll", "type")
                else -> false
            }
        }
        return matched.ifEmpty { all }
    }

    fun buildPlan(goal: String, maxSteps: Int = 5): AgentPlan {
        val trimmed = goal.trim()
        val agentType = classifyAgentType(trimmed)
        val candidateTools = selectCandidateTools(trimmed, agentType)
        val safeMax = maxSteps.coerceIn(1, 10)

        val steps = mutableListOf<TaskStep>()
        steps += TaskStep(
            stepNumber = 1,
            title = "Observe & Understand",
            description = "Inspect context, permissions, and available tools for: $trimmed",
            status = TaskStatus.Pending,
        )

        if (candidateTools.isNotEmpty() && steps.size < safeMax) {
            val primaryTool = candidateTools.first()
            steps += TaskStep(
                stepNumber = steps.size + 1,
                title = "Execute ${primaryTool.name}",
                description = "Invoke '${primaryTool.name}' to fulfill the request.",
                toolName = primaryTool.name,
                status = TaskStatus.Pending,
            )
        }

        if (steps.size < safeMax) {
            steps += TaskStep(
                stepNumber = steps.size + 1,
                title = "Verify & Respond",
                description = "Verify execution outcome and summarize clearly for the user.",
                status = TaskStatus.Pending,
            )
        }

        return AgentPlan(
            goal = trimmed,
            agentType = agentType,
            candidateTools = candidateTools,
            steps = steps,
        )
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }
}
