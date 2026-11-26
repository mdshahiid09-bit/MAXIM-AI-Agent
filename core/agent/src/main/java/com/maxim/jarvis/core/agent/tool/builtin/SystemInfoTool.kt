package com.maxim.jarvis.core.agent.tool.builtin

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.formatFileSize
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reports real Android device hardware, OS version, memory, and storage statistics.
 */
@Singleton
class SystemInfoTool @Inject constructor(
    @ApplicationContext private val context: Context,
) : AgentTool {

    override val name: String = "system_info"
    override val description: String =
        "Inspect device model, Android OS version, available RAM, internal storage, and current local time."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.LOW
    override val parametersSchemaJson: String = """{"type":"object","properties":{}}"""

    override suspend fun execute(argumentsJson: String): ToolResult {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo().also { info ->
            activityManager?.getMemoryInfo(info)
        }

        val statFs = StatFs(context.filesDir.absolutePath)
        val totalStorage = statFs.totalBytes
        val freeStorage = statFs.availableBytes

        val infoText = buildString {
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("RAM: ${memInfo.availMem.formatFileSize()} available / ${memInfo.totalMem.formatFileSize()} total")
            appendLine("Internal Storage: ${freeStorage.formatFileSize()} free / ${totalStorage.formatFileSize()} total")
            append("Local Time: ${DateTimeUtil.formatDateTime(DateTimeUtil.nowEpochMillis())}")
        }
        return ToolResult.ok(infoText)
    }
}
