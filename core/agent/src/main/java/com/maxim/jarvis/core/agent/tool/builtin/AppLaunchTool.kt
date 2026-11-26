package com.maxim.jarvis.core.agent.tool.builtin

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Launches installed Android applications by package name or app label using [PackageManager].
 */
@Singleton
class AppLaunchTool @Inject constructor(
    @ApplicationContext private val context: Context,
) : AgentTool {

    override val name: String = "launch_app"
    override val description: String =
        "Launch an installed Android application by its display name or package name."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.MEDIUM
    override val parametersSchemaJson: String =
        """{"type":"object","properties":{"appName":{"type":"string","description":"App display name or package name"}},"required":["appName"]}"""

    override suspend fun execute(argumentsJson: String): ToolResult {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val query = args.string("appName") ?: args.string("packageName")
            ?: return ToolResult.fail("Missing required parameter 'appName'.")

        val pm = context.packageManager

        // Direct package match first
        val directIntent = pm.getLaunchIntentForPackage(query)
        if (directIntent != null) {
            return startResolvedIntent(directIntent, query)
        }

        // Search installed launcher activities by label
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        val match = activities.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString()
            label.equals(query, ignoreCase = true) ||
                label.contains(query, ignoreCase = true) ||
                resolveInfo.activityInfo.packageName.equals(query, ignoreCase = true)
        } ?: return ToolResult.fail("No launchable app found matching '$query'.")

        val pkg = match.activityInfo.packageName
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
            ?: return ToolResult.fail("App '$pkg' has no launchable main activity.")

        val label = match.loadLabel(pm).toString()
        return startResolvedIntent(launchIntent, "$label ($pkg)")
    }

    private fun startResolvedIntent(intent: Intent, displayLabel: String): ToolResult = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        ToolResult.ok("Launched $displayLabel.")
    } catch (t: Throwable) {
        ToolResult.fail("Failed to launch $displayLabel: ${t.message}")
    }
}
