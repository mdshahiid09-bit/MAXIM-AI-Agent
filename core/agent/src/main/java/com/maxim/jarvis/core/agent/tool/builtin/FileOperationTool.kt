package com.maxim.jarvis.core.agent.tool.builtin

import android.content.Context
import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.formatFileSize
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Performs sandboxed file operations (list, read, write, delete) inside MAXIM's
 * app-private `agent_workspace` directory. Path traversal outside the workspace is rejected.
 */
@Singleton
class FileOperationTool @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AgentTool {

    override val name: String = "file_operation"
    override val description: String =
        "List, read, write, or delete files inside MAXIM's sandboxed workspace directory."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.HIGH
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "operation": { "type": "string", "enum": ["list", "read", "write", "delete"] },
            "path": { "type": "string", "description": "Relative path within workspace" },
            "content": { "type": "string", "description": "Content to write for 'write' operation" }
          },
          "required": ["operation"]
        }
    """.trimIndent()

    private val workspaceDir: File
        get() = File(context.filesDir, WORKSPACE_DIR_NAME).apply { mkdirs() }

    override suspend fun execute(argumentsJson: String): ToolResult = withContext(ioDispatcher) {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val operation = args.string("operation")?.lowercase()
            ?: return@withContext ToolResult.fail("Missing required parameter 'operation'.")
        val relativePath = args.string("path").orEmpty()

        val target = resolveSafePath(relativePath)
            ?: return@withContext ToolResult.fail("Access denied: path escapes app workspace.")

        when (operation) {
            "list" -> listDirectory(target)
            "read" -> readFile(target)
            "write" -> writeFile(target, args.string("content").orEmpty())
            "delete" -> deleteFile(target)
            else -> ToolResult.fail("Unsupported file operation '$operation'.")
        }
    }

    private fun resolveSafePath(relativePath: String): File? {
        val rootCanonical = workspaceDir.canonicalFile
        val candidate = if (relativePath.isBlank()) {
            rootCanonical
        } else {
            File(rootCanonical, relativePath).canonicalFile
        }
        val rootPath = rootCanonical.path
        val candidatePath = candidate.path
        return if (candidatePath == rootPath || candidatePath.startsWith("$rootPath${File.separator}")) {
            candidate
        } else {
            null
        }
    }

    private fun listDirectory(dir: File): ToolResult {
        if (!dir.exists() || !dir.isDirectory) {
            return ToolResult.fail("Directory not found: ${dir.name}")
        }
        val entries = dir.listFiles().orEmpty().sortedBy { it.name }
        if (entries.isEmpty()) {
            return ToolResult.ok("Workspace directory is empty.")
        }
        val summary = entries.joinToString("\n") { file ->
            val type = if (file.isDirectory) "DIR " else "FILE"
            "$type ${file.name} (${file.length().formatFileSize()})"
        }
        return ToolResult.ok(summary)
    }

    private fun readFile(file: File): ToolResult {
        if (!file.exists() || !file.isFile) {
            return ToolResult.fail("File not found: ${file.name}")
        }
        if (file.length() > MAX_READ_BYTES) {
            return ToolResult.fail("File exceeds maximum readable size of ${MAX_READ_BYTES.formatFileSize()}.")
        }
        return ToolResult.ok(file.readText(Charsets.UTF_8))
    }

    private fun writeFile(file: File, content: String): ToolResult {
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
        return ToolResult.ok("Wrote ${content.toByteArray(Charsets.UTF_8).size} bytes to ${file.name}.")
    }

    private fun deleteFile(file: File): ToolResult {
        if (!file.exists()) {
            return ToolResult.fail("File does not exist: ${file.name}")
        }
        val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
        return if (deleted) {
            ToolResult.ok("Deleted ${file.name}.")
        } else {
            ToolResult.fail("Failed to delete ${file.name}.")
        }
    }

    companion object {
        private const val WORKSPACE_DIR_NAME = "agent_workspace"
        private const val MAX_READ_BYTES = 262_144L
    }
}
