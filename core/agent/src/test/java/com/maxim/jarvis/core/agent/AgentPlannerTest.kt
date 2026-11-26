package com.maxim.jarvis.core.agent

import com.maxim.jarvis.core.agent.accessibility.AccessibilityController
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolRegistry
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.domain.model.AgentType
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPlannerTest {

    private fun createRegistry(): ToolRegistry {
        val registry = ToolRegistry(
            appLaunchTool = mockk(relaxed = true),
            deviceControlTool = mockk(relaxed = true),
            webSearchTool = mockk(relaxed = true),
            reminderTool = mockk(relaxed = true),
            fileOperationTool = mockk(relaxed = true),
            systemInfoTool = mockk(relaxed = true),
            clipboardTool = mockk(relaxed = true),
            accessibilityTool = mockk(relaxed = true),
        )
        registry.register(
            object : AgentTool {
                override val name = "web_search"
                override val description = "Search web"
                override val parametersSchemaJson = "{}"
                override val riskLevel = ToolRiskLevel.LOW
                override suspend fun execute(argumentsJson: String) = ToolResult.ok("ok")
            },
        )
        return registry
    }

    @Test
    fun `classifyAgentType identifies research and device control tasks`() {
        val planner = AgentPlanner(createRegistry())
        assertEquals(AgentType.Research, planner.classifyAgentType("Search Wikipedia for Kotlin coroutines"))
        assertEquals(AgentType.DeviceControl, planner.classifyAgentType("Turn on the flashlight"))
        assertEquals(AgentType.FileManager, planner.classifyAgentType("Read file notes.txt from workspace"))
    }

    @Test
    fun `buildPlan creates bounded steps and selects candidate tools`() {
        val planner = AgentPlanner(createRegistry())
        val plan = planner.buildPlan("Search web for Android 15 updates", maxSteps = 3)

        assertEquals(AgentType.Research, plan.agentType)
        assertTrue(plan.steps.size in 2..3)
        assertTrue(plan.candidateTools.any { it.name == "web_search" })
        // Ensure AccessibilityController is referenced cleanly in package
        assertEquals(false, AccessibilityController().isServiceConnected.value)
    }
}
