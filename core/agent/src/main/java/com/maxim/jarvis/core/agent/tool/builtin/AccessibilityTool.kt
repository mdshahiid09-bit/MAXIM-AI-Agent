package com.maxim.jarvis.core.agent.tool.builtin

import com.maxim.jarvis.core.agent.accessibility.AccessibilityController
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.bool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.float
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.long
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dispatches UI inspection and gesture actions through [AccessibilityController] when the user
 * has explicitly enabled MAXIM's Accessibility Service.
 */
@Singleton
class AccessibilityTool @Inject constructor(
    private val accessibilityController: AccessibilityController,
) : AgentTool {

    override val name: String = "accessibility_ui"
    override val description: String =
        "Read visible UI elements or perform tap, swipe, scroll, or text input via MAXIM Accessibility Service."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.HIGH
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "action": { "type": "string", "enum": ["read_screen", "tap", "swipe", "scroll", "type_text"] },
            "x": { "type": "number" },
            "y": { "type": "number" },
            "endX": { "type": "number" },
            "endY": { "type": "number" },
            "durationMs": { "type": "integer" },
            "forward": { "type": "boolean" },
            "text": { "type": "string" }
          },
          "required": ["action"]
        }
    """.trimIndent()

    override suspend fun execute(argumentsJson: String): ToolResult {
        if (!accessibilityController.isServiceConnected.value) {
            return ToolResult.fail(
                "MAXIM Accessibility Service is not enabled. Ask the user to enable it in Android Accessibility Settings.",
            )
        }

        val args = ToolArgsParser.parseObject(argumentsJson)
        val action = args.string("action")?.lowercase()
            ?: return ToolResult.fail("Missing required parameter 'action'.")

        return when (action) {
            "read_screen" -> {
                val nodes = accessibilityController.readVisibleNodes()
                if (nodes.isEmpty()) {
                    ToolResult.ok(accessibilityController.screenSummary.value ?: "No visible UI nodes detected.")
                } else {
                    val formatted = nodes.take(30).joinToString("\n") { node ->
                        val label = node.text.ifBlank { node.contentDescription }.ifBlank { node.className }
                        "- [$label] clickable=${node.isClickable} editable=${node.isEditable} (${node.boundsSummary})"
                    }
                    ToolResult.ok(formatted)
                }
            }

            "tap" -> {
                val x = args.float("x") ?: return ToolResult.fail("Missing 'x' coordinate.")
                val y = args.float("y") ?: return ToolResult.fail("Missing 'y' coordinate.")
                if (accessibilityController.dispatchTap(x, y)) {
                    ToolResult.ok("Tapped at ($x, $y).")
                } else {
                    ToolResult.fail("Failed to dispatch tap at ($x, $y).")
                }
            }

            "swipe" -> {
                val startX = args.float("x") ?: return ToolResult.fail("Missing 'x' start coordinate.")
                val startY = args.float("y") ?: return ToolResult.fail("Missing 'y' start coordinate.")
                val endX = args.float("endX") ?: return ToolResult.fail("Missing 'endX' coordinate.")
                val endY = args.float("endY") ?: return ToolResult.fail("Missing 'endY' coordinate.")
                val duration = (args.long("durationMs") ?: 300L).coerceIn(50L, 2_000L)
                if (accessibilityController.dispatchSwipe(startX, startY, endX, endY, duration)) {
                    ToolResult.ok("Swiped from ($startX, $startY) to ($endX, $endY).")
                } else {
                    ToolResult.fail("Failed to dispatch swipe.")
                }
            }

            "scroll" -> {
                val forward = args.bool("forward") ?: true
                if (accessibilityController.dispatchScroll(forward)) {
                    ToolResult.ok("Scrolled ${if (forward) "forward" else "backward"}.")
                } else {
                    ToolResult.fail("Failed to scroll current view.")
                }
            }

            "type_text" -> {
                val text = args.string("text") ?: return ToolResult.fail("Missing 'text' parameter.")
                if (accessibilityController.dispatchTypeText(text)) {
                    ToolResult.ok("Typed text into focused field.")
                } else {
                    ToolResult.fail("Failed to type text (no editable node focused).")
                }
            }

            else -> ToolResult.fail("Unsupported accessibility action '$action'.")
        }
    }
}
