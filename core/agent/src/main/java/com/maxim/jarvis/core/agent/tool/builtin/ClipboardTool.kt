package com.maxim.jarvis.core.agent.tool.builtin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Reads from or writes plain text to the Android system [ClipboardManager].
 */
@Singleton
class ClipboardTool @Inject constructor(
    @ApplicationContext private val context: Context,
) : AgentTool {

    override val name: String = "clipboard"
    override val description: String = "Read or copy plain text to the Android system clipboard."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.LOW
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "action": { "type": "string", "enum": ["read", "write"] },
            "text": { "type": "string" }
          },
          "required": ["action"]
        }
    """.trimIndent()

    private val mainHandler = Handler(Looper.getMainLooper())

    override suspend fun execute(argumentsJson: String): ToolResult {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val action = args.string("action")?.lowercase()
            ?: return ToolResult.fail("Missing required parameter 'action'.")

        return runOnMain {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@runOnMain ToolResult.fail("ClipboardManager unavailable.")

            when (action) {
                "write" -> {
                    val text = args.string("text")
                        ?: return@runOnMain ToolResult.fail("Missing 'text' parameter for clipboard write.")
                    clipboard.setPrimaryClip(ClipData.newPlainText("MAXIM", text))
                    ToolResult.ok("Copied ${text.length} characters to clipboard.")
                }

                "read" -> {
                    val clip = clipboard.primaryClip
                    if (clip == null || clip.itemCount == 0) {
                        ToolResult.ok("Clipboard is empty.")
                    } else {
                        val itemText = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                        if (itemText.isBlank()) {
                            ToolResult.ok("Clipboard contains no readable text.")
                        } else {
                            ToolResult.ok(itemText)
                        }
                    }
                }

                else -> ToolResult.fail("Unsupported clipboard action '$action'.")
            }
        }
    }

    private suspend fun <T> runOnMain(block: () -> T): T = suspendCancellableCoroutine { cont ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cont.resume(block())
        } else {
            mainHandler.post {
                if (cont.isActive) {
                    cont.resume(block())
                }
            }
        }
    }
}
