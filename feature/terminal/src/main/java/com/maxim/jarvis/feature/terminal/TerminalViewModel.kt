package com.maxim.jarvis.feature.terminal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

enum class TerminalShell(val label: String, val executable: String) {
    SH("sh", "sh"),
    SYSTEM_SH("/system/bin/sh", "/system/bin/sh"),
}

enum class TerminalLineType {
    COMMAND,
    STDOUT,
    STDERR,
    SYSTEM,
    EXIT_CODE,
}

data class TerminalLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val type: TerminalLineType,
    val timestamp: Long = DateTimeUtil.nowEpochMillis(),
)

data class TerminalSessionState(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val shell: TerminalShell = TerminalShell.SH,
    val workingDirectory: String,
    val lines: List<TerminalLine> = emptyList(),
    val commandHistory: List<String> = emptyList(),
    val historyCursor: Int = -1,
    val isRunning: Boolean = false,
    val lastExitCode: Int? = null,
)

data class PendingCommandConfirmation(
    val sessionId: String,
    val command: String,
    val assessment: CommandRiskAssessment,
)

data class TerminalUiState(
    val sessions: List<TerminalSessionState> = emptyList(),
    val activeSessionId: String = "",
    val commandInput: String = "",
    val pendingConfirmation: PendingCommandConfirmation? = null,
    val statusMessage: String? = null,
) {
    val activeSession: TerminalSessionState?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
}

@HiltViewModel
class TerminalViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val riskClassifier = CommandRiskClassifier()
    private val runningProcesses = ConcurrentHashMap<String, Process>()
    private val runningJobs = ConcurrentHashMap<String, Job>()

    private val sandboxRoot: File by lazy {
        context.filesDir.apply { if (!exists()) mkdirs() }
    }

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    private fun createInitialState(): TerminalUiState {
        val initialSession = createSessionState(index = 1)
        return TerminalUiState(
            sessions = listOf(initialSession),
            activeSessionId = initialSession.id,
        )
    }

    private fun createSessionState(index: Int): TerminalSessionState {
        val workDir = sandboxRoot.absolutePath
        return TerminalSessionState(
            title = "Session $index",
            workingDirectory = workDir,
            lines = listOf(
                TerminalLine(
                    text = "MAXIM Sandbox Terminal initialized in $workDir",
                    type = TerminalLineType.SYSTEM,
                ),
                TerminalLine(
                    text = "CAUTION, DANGEROUS, and AI-suggested commands require explicit confirmation.",
                    type = TerminalLineType.SYSTEM,
                ),
            ),
        )
    }

    fun onCommandInputChanged(value: String) {
        _uiState.update { it.copy(commandInput = value) }
    }

    fun createNewSession() {
        _uiState.update { state ->
            val nextIndex = state.sessions.size + 1
            val newSession = createSessionState(nextIndex)
            state.copy(
                sessions = state.sessions + newSession,
                activeSessionId = newSession.id,
                commandInput = "",
            )
        }
    }

    fun selectSession(sessionId: String) {
        _uiState.update { state ->
            if (state.sessions.any { it.id == sessionId }) {
                state.copy(activeSessionId = sessionId)
            } else {
                state
            }
        }
    }

    fun closeSession(sessionId: String) {
        val currentState = _uiState.value
        if (currentState.sessions.size <= 1) return

        cancelSessionExecution(sessionId)
        _uiState.update { state ->
            val remaining = state.sessions.filterNot { it.id == sessionId }
            val nextActive = if (state.activeSessionId == sessionId) {
                remaining.firstOrNull()?.id.orEmpty()
            } else {
                state.activeSessionId
            }
            state.copy(
                sessions = remaining,
                activeSessionId = nextActive,
            )
        }
    }

    fun selectShell(shell: TerminalShell) {
        val activeId = _uiState.value.activeSession?.id ?: return
        updateSession(activeId) { session ->
            session.copy(
                shell = shell,
                lines = session.lines + TerminalLine(
                    text = "Switched shell to ${shell.label}",
                    type = TerminalLineType.SYSTEM,
                ),
            )
        }
    }

    fun navigateHistoryUp() {
        val session = _uiState.value.activeSession ?: return
        if (session.commandHistory.isEmpty()) return

        val nextCursor = if (session.historyCursor == -1) {
            session.commandHistory.lastIndex
        } else {
            (session.historyCursor - 1).coerceAtLeast(0)
        }
        val command = session.commandHistory[nextCursor]
        updateSession(session.id) { it.copy(historyCursor = nextCursor) }
        _uiState.update { it.copy(commandInput = command) }
    }

    fun navigateHistoryDown() {
        val session = _uiState.value.activeSession ?: return
        if (session.commandHistory.isEmpty() || session.historyCursor == -1) return

        val nextCursor = session.historyCursor + 1
        if (nextCursor > session.commandHistory.lastIndex) {
            updateSession(session.id) { it.copy(historyCursor = -1) }
            _uiState.update { it.copy(commandInput = "") }
        } else {
            val command = session.commandHistory[nextCursor]
            updateSession(session.id) { it.copy(historyCursor = nextCursor) }
            _uiState.update { it.copy(commandInput = command) }
        }
    }

    fun submitCommand(
        rawCommand: String = _uiState.value.commandInput,
        isAiSuggested: Boolean = false,
    ) {
        val command = rawCommand.trim()
        val session = _uiState.value.activeSession ?: return
        if (command.isEmpty()) return
        if (session.isRunning) {
            _uiState.update { it.copy(statusMessage = "A command is already running in ${session.title}.") }
            return
        }

        _uiState.update { it.copy(commandInput = "") }

        if (command == "clear" && !isAiSuggested) {
            clearActiveSessionLogs()
            recordHistory(session.id, command)
            return
        }

        if ((command == "cd" || command.startsWith("cd ")) && !isAiSuggested &&
            !command.contains(";") && !command.contains("&&") && !command.contains("|")
        ) {
            handleChangeDirectory(session, command)
            recordHistory(session.id, command)
            return
        }

        val assessment = riskClassifier.classify(command, isAiSuggested = isAiSuggested)
        if (assessment.requiresConfirmation) {
            _uiState.update {
                it.copy(
                    pendingConfirmation = PendingCommandConfirmation(
                        sessionId = session.id,
                        command = command,
                        assessment = assessment,
                    ),
                )
            }
            return
        }

        executeCommand(session.id, command)
    }

    fun confirmPendingCommand() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        executeCommand(pending.sessionId, pending.command)
    }

    fun dismissPendingCommand() {
        val pending = _uiState.value.pendingConfirmation ?: return
        _uiState.update { it.copy(pendingConfirmation = null) }
        appendLine(
            sessionId = pending.sessionId,
            line = TerminalLine(
                text = "Cancelled [${pending.assessment.level.label}]: ${pending.command}",
                type = TerminalLineType.SYSTEM,
            ),
        )
    }

    fun cancelRunningCommand() {
        val session = _uiState.value.activeSession ?: return
        if (!session.isRunning) return
        cancelSessionExecution(session.id)
        appendLine(
            sessionId = session.id,
            line = TerminalLine(
                text = "Process terminated by user.",
                type = TerminalLineType.SYSTEM,
            ),
        )
        updateSession(session.id) { it.copy(isRunning = false, lastExitCode = -1) }
    }

    fun clearActiveSessionLogs() {
        val session = _uiState.value.activeSession ?: return
        updateSession(session.id) {
            it.copy(
                lines = listOf(
                    TerminalLine(
                        text = "Logs cleared. Working directory: ${it.workingDirectory}",
                        type = TerminalLineType.SYSTEM,
                    ),
                ),
            )
        }
    }

    fun buildExportLogText(): String {
        val session = _uiState.value.activeSession ?: return ""
        return buildString {
            appendLine("=== MAXIM Terminal Export (${session.title}) ===")
            appendLine("Shell: ${session.shell.executable}")
            appendLine("Working Directory: ${session.workingDirectory}")
            appendLine()
            session.lines.forEach { line ->
                val prefix = when (line.type) {
                    TerminalLineType.COMMAND -> "$ "
                    TerminalLineType.STDOUT -> ""
                    TerminalLineType.STDERR -> "[ERR] "
                    TerminalLineType.SYSTEM -> "[SYS] "
                    TerminalLineType.EXIT_CODE -> "[EXIT] "
                }
                appendLine("$prefix${line.text}")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun handleChangeDirectory(session: TerminalSessionState, command: String) {
        val targetArg = command.removePrefix("cd").trim()
        val currentDir = File(session.workingDirectory)
        val resolvedDir = when {
            targetArg.isEmpty() || targetArg == "~" -> sandboxRoot
            targetArg.startsWith("/") -> File(targetArg)
            else -> File(currentDir, targetArg)
        }.canonicalFile

        appendLine(
            sessionId = session.id,
            line = TerminalLine(text = "${currentDir.name}> $command", type = TerminalLineType.COMMAND),
        )

        if (resolvedDir.exists() && resolvedDir.isDirectory) {
            updateSession(session.id) {
                it.copy(
                    workingDirectory = resolvedDir.absolutePath,
                    lastExitCode = 0,
                )
            }
        } else {
            appendLine(
                sessionId = session.id,
                line = TerminalLine(
                    text = "cd: ${resolvedDir.absolutePath}: No such directory",
                    type = TerminalLineType.STDERR,
                ),
            )
            updateSession(session.id) { it.copy(lastExitCode = 1) }
        }
    }

    private fun executeCommand(sessionId: String, command: String) {
        val session = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
        val workingDir = File(session.workingDirectory).takeIf { it.exists() && it.isDirectory } ?: sandboxRoot

        recordHistory(sessionId, command)
        appendLine(
            sessionId = sessionId,
            line = TerminalLine(text = "${workingDir.name}> $command", type = TerminalLineType.COMMAND),
        )
        updateSession(sessionId) { it.copy(isRunning = true, lastExitCode = null) }

        val job = viewModelScope.launch {
            try {
                val exitCode = withContext(ioDispatcher) {
                    val process = ProcessBuilder(session.shell.executable, "-c", command)
                        .directory(workingDir)
                        .redirectErrorStream(false)
                        .start()

                    runningProcesses[sessionId] = process

                    val stdoutReader = async {
                        BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                appendLine(
                                    sessionId = sessionId,
                                    line = TerminalLine(text = line.orEmpty(), type = TerminalLineType.STDOUT),
                                )
                            }
                        }
                    }

                    val stderrReader = async {
                        BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                appendLine(
                                    sessionId = sessionId,
                                    line = TerminalLine(text = line.orEmpty(), type = TerminalLineType.STDERR),
                                )
                            }
                        }
                    }

                    awaitAll(stdoutReader, stderrReader)
                    process.waitFor()
                }

                appendLine(
                    sessionId = sessionId,
                    line = TerminalLine(
                        text = "Process exited with code $exitCode",
                        type = TerminalLineType.EXIT_CODE,
                    ),
                )
                updateSession(sessionId) { it.copy(isRunning = false, lastExitCode = exitCode) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                Timber.w(t, "Terminal command execution failed")
                appendLine(
                    sessionId = sessionId,
                    line = TerminalLine(
                        text = t.message ?: "Command execution failed",
                        type = TerminalLineType.STDERR,
                    ),
                )
                updateSession(sessionId) { it.copy(isRunning = false, lastExitCode = 1) }
            } finally {
                runningProcesses.remove(sessionId)
                runningJobs.remove(sessionId)
            }
        }
        runningJobs[sessionId] = job
    }

    private fun cancelSessionExecution(sessionId: String) {
        runningProcesses.remove(sessionId)?.let { process ->
            runCatching {
                process.destroy()
                if (process.isAlive) {
                    process.destroyForcibly()
                }
            }
        }
        runningJobs.remove(sessionId)?.cancel()
    }

    private fun recordHistory(sessionId: String, command: String) {
        updateSession(sessionId) { session ->
            val updated = (session.commandHistory.filterNot { it == command } + command).takeLast(100)
            session.copy(commandHistory = updated, historyCursor = -1)
        }
    }

    private fun appendLine(sessionId: String, line: TerminalLine) {
        updateSession(sessionId) { session ->
            val updatedLines = (session.lines + line).takeLast(MAX_LINES_PER_SESSION)
            session.copy(lines = updatedLines)
        }
    }

    private fun updateSession(
        sessionId: String,
        transform: (TerminalSessionState) -> TerminalSessionState,
    ) {
        _uiState.update { state ->
            state.copy(
                sessions = state.sessions.map { session ->
                    if (session.id == sessionId) transform(session) else session
                },
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        runningProcesses.keys.toList().forEach(::cancelSessionExecution)
    }

    companion object {
        private const val MAX_LINES_PER_SESSION = 1500
    }
}
