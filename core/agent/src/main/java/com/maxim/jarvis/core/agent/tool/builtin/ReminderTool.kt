package com.maxim.jarvis.core.agent.tool.builtin

import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.long
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.notifications.ReminderScheduler
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.RepeatInterval
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules persistent reminders backed by WorkManager and Room via [ReminderScheduler].
 */
@Singleton
class ReminderTool @Inject constructor(
    private val reminderScheduler: ReminderScheduler,
) : AgentTool {

    override val name: String = "schedule_reminder"
    override val description: String =
        "Schedule a persistent reminder notification after a delay in minutes or at an epoch timestamp."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.LOW
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "title": { "type": "string" },
            "message": { "type": "string" },
            "delayMinutes": { "type": "integer", "minimum": 1 },
            "scheduledAtMs": { "type": "integer" },
            "repeat": { "type": "string", "enum": ["none", "hourly", "daily", "weekly", "monthly"] }
          },
          "required": ["title"]
        }
    """.trimIndent()

    override suspend fun execute(argumentsJson: String): ToolResult {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val title = args.string("title")
            ?: return ToolResult.fail("Missing required parameter 'title'.")
        val message = args.string("message").orEmpty()
        val now = DateTimeUtil.nowEpochMillis()
        val scheduledAt = args.long("scheduledAtMs")?.takeIf { it > now }
            ?: (now + (args.long("delayMinutes") ?: 15L).coerceAtLeast(1L) * 60_000L)
        val repeat = RepeatInterval.fromStorageKey(args.string("repeat"))

        val reminder = Reminder(
            title = title,
            message = message,
            scheduledAt = scheduledAt,
            repeatInterval = repeat,
        )
        reminderScheduler.scheduleReminder(reminder)
        return ToolResult.ok(
            "Scheduled reminder '${reminder.title}' for ${DateTimeUtil.formatDateTime(scheduledAt)} (id=${reminder.id}).",
        )
    }
}
