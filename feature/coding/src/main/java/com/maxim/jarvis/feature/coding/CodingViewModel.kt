package com.maxim.jarvis.feature.coding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.usecase.GetAiResponseUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class CodingAction(val label: String, val instruction: String) {
    EXPLAIN("Explain", "Explain clearly how this code works, including data flow and edge cases."),
    DEBUG("Debug", "Identify bugs, potential crashes, race conditions, or logic errors and provide the corrected code."),
    REFACTOR("Refactor", "Refactor this code for clarity, modularity, and best practices, returning the improved code."),
    CODE_REVIEW("Code Review", "Perform a thorough senior code review covering correctness, performance, and security."),
    GENERATE_TESTS("Generate Tests", "Write comprehensive unit tests covering normal cases and edge cases."),
    BUILD_TROUBLESHOOT("Build Troubleshoot", "Diagnose likely compiler, dependency, or Gradle/build issues in this snippet and show how to fix them."),
}

enum class CodingTab(val label: String) {
    EDITOR("Editor"),
    ASSISTANT("AI Assistant"),
}

enum class DiffLineType {
    UNCHANGED,
    ADDED,
    REMOVED,
}

data class DiffLine(
    val type: DiffLineType,
    val text: String,
)

data class CodeDiffPreview(
    val originalCode: String,
    val proposedCode: String,
    val diffLines: List<DiffLine>,
)

data class CodingChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val content: String,
    val extractedCode: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
)

data class CodingUiState(
    val fileName: String = "Main.kt",
    val language: CodingLanguage = CodingLanguage.KOTLIN,
    val codeContent: String = DEFAULT_SAMPLE_CODE,
    val showHighlightedPreview: Boolean = false,
    val activeTab: CodingTab = CodingTab.EDITOR,
    val promptInput: String = "",
    val messages: List<CodingChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val pendingDiff: CodeDiffPreview? = null,
    val statusMessage: String? = null,
)

@HiltViewModel
class CodingViewModel @Inject constructor(
    private val getAiResponseUseCase: GetAiResponseUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CodingUiState())
    val uiState: StateFlow<CodingUiState> = _uiState.asStateFlow()

    private var generationJob: Job? = null

    fun onCodeChanged(newCode: String) {
        _uiState.update { it.copy(codeContent = newCode) }
    }

    fun onLanguageSelected(language: CodingLanguage) {
        _uiState.update { state ->
            val baseName = state.fileName.substringBeforeLast('.', state.fileName)
            state.copy(
                language = language,
                fileName = "$baseName.${language.defaultExtension}",
            )
        }
    }

    fun onTabSelected(tab: CodingTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleHighlightedPreview() {
        _uiState.update { it.copy(showHighlightedPreview = !it.showHighlightedPreview) }
    }

    fun onPromptChanged(prompt: String) {
        _uiState.update { it.copy(promptInput = prompt) }
    }

    fun loadFile(fileName: String, content: String) {
        val detectedLanguage = CodingLanguage.fromFileName(fileName)
        _uiState.update {
            it.copy(
                fileName = fileName,
                language = detectedLanguage,
                codeContent = content,
                statusMessage = "Loaded $fileName (${detectedLanguage.displayName})",
            )
        }
    }

    fun clearCode() {
        _uiState.update { it.copy(codeContent = "") }
    }

    fun runAction(action: CodingAction) {
        sendPrompt(promptText = action.instruction, labelPrefix = "[${action.label}] ")
    }

    fun sendPrompt(
        promptText: String = _uiState.value.promptInput,
        labelPrefix: String = "",
    ) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _uiState.value.isGenerating) return

        val stateSnapshot = _uiState.value
        val userMessage = CodingChatMessage(
            isUser = true,
            content = "$labelPrefix$trimmed",
        )
        val assistantMessageId = UUID.randomUUID().toString()
        val assistantPlaceholder = CodingChatMessage(
            id = assistantMessageId,
            isUser = false,
            content = "",
            isStreaming = true,
        )

        _uiState.update {
            it.copy(
                promptInput = if (labelPrefix.isEmpty()) "" else it.promptInput,
                messages = it.messages + userMessage + assistantPlaceholder,
                isGenerating = true,
                activeTab = CodingTab.ASSISTANT,
            )
        }

        val conversationId = "coding-studio"
        val promptWithCode = buildString {
            appendLine("File: ${stateSnapshot.fileName} (${stateSnapshot.language.displayName})")
            appendLine("Request: $trimmed")
            if (stateSnapshot.codeContent.isNotBlank()) {
                appendLine()
                appendLine("Current Code:")
                appendLine("```${stateSnapshot.language.defaultExtension}")
                appendLine(stateSnapshot.codeContent)
                appendLine("```")
            }
        }

        val requestMessages = listOf(
            Message(
                conversationId = conversationId,
                role = Role.User,
                content = promptWithCode,
            ),
        )

        generationJob?.cancel()
        generationJob = viewModelScope.launch(ioDispatcher) {
            val contentBuilder = StringBuilder()
            try {
                getAiResponseUseCase(
                    messages = requestMessages,
                    systemPrompt = CODING_SYSTEM_PROMPT,
                    chatMode = ChatMode.Coding,
                    taskTypeOverride = TaskType.Coding,
                ).collect { chunk ->
                    when (chunk) {
                        is AiStreamChunk.Started -> Unit
                        is AiStreamChunk.ContentDelta -> {
                            contentBuilder.append(chunk.text)
                            updateAssistantMessage(
                                id = assistantMessageId,
                                content = contentBuilder.toString(),
                                isStreaming = true,
                            )
                        }
                        is AiStreamChunk.ReasoningDelta -> Unit
                        is AiStreamChunk.ToolCallReceived -> Unit
                        is AiStreamChunk.Completed -> {
                            val finalContent = chunk.fullContent.ifBlank { contentBuilder.toString() }
                            updateAssistantMessage(
                                id = assistantMessageId,
                                content = finalContent,
                                extractedCode = extractFirstCodeBlock(finalContent),
                                isStreaming = false,
                            )
                            _uiState.update { it.copy(isGenerating = false) }
                        }
                        is AiStreamChunk.Error -> {
                            val fallback = contentBuilder.toString()
                            updateAssistantMessage(
                                id = assistantMessageId,
                                content = if (fallback.isNotBlank()) {
                                    "$fallback\n\n[Error: ${chunk.message}]"
                                } else {
                                    chunk.message
                                },
                                isStreaming = false,
                                isError = true,
                            )
                            _uiState.update { it.copy(isGenerating = false) }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                updateAssistantMessage(
                    id = assistantMessageId,
                    content = contentBuilder.toString().ifBlank { "Generation stopped." },
                    extractedCode = extractFirstCodeBlock(contentBuilder.toString()),
                    isStreaming = false,
                )
                _uiState.update { it.copy(isGenerating = false) }
                throw cancelled
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        _uiState.update { it.copy(isGenerating = false) }
    }

    fun previewDiff(proposedCode: String) {
        val original = _uiState.value.codeContent
        val diffLines = computeLineDiff(original, proposedCode)
        _uiState.update {
            it.copy(
                pendingDiff = CodeDiffPreview(
                    originalCode = original,
                    proposedCode = proposedCode,
                    diffLines = diffLines,
                ),
            )
        }
    }

    fun confirmApplyDiff() {
        val diff = _uiState.value.pendingDiff ?: return
        _uiState.update {
            it.copy(
                codeContent = diff.proposedCode,
                pendingDiff = null,
                statusMessage = "Applied AI edit to ${it.fileName}",
            )
        }
    }

    fun dismissDiffPreview() {
        _uiState.update { it.copy(pendingDiff = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun updateAssistantMessage(
        id: String,
        content: String,
        extractedCode: String? = null,
        isStreaming: Boolean,
        isError: Boolean = false,
    ) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == id) {
                        msg.copy(
                            content = content,
                            extractedCode = extractedCode ?: msg.extractedCode,
                            isStreaming = isStreaming,
                            isError = isError,
                        )
                    } else {
                        msg
                    }
                },
            )
        }
    }

    private fun extractFirstCodeBlock(markdown: String): String? {
        val regex = Regex("""```[A-Za-z0-9_+-]*\n([\s\S]*?)```""")
        return regex.find(markdown)?.groupValues?.getOrNull(1)?.trimEnd()
    }

    private fun computeLineDiff(original: String, proposed: String): List<DiffLine> {
        val oldLines = original.lines()
        val newLines = proposed.lines()
        val oldSet = oldLines.toSet()
        val newSet = newLines.toSet()
        val result = mutableListOf<DiffLine>()

        var i = 0
        var j = 0
        while (i < oldLines.size || j < newLines.size) {
            when {
                i < oldLines.size && j < newLines.size && oldLines[i] == newLines[j] -> {
                    result += DiffLine(DiffLineType.UNCHANGED, oldLines[i])
                    i++
                    j++
                }
                i < oldLines.size && oldLines[i] !in newSet -> {
                    result += DiffLine(DiffLineType.REMOVED, oldLines[i])
                    i++
                }
                j < newLines.size && newLines[j] !in oldSet -> {
                    result += DiffLine(DiffLineType.ADDED, newLines[j])
                    j++
                }
                i < oldLines.size -> {
                    result += DiffLine(DiffLineType.REMOVED, oldLines[i])
                    i++
                }
                else -> {
                    result += DiffLine(DiffLineType.ADDED, newLines[j])
                    j++
                }
            }
        }
        return result
    }

    companion object {
        private const val CODING_SYSTEM_PROMPT =
            "You are MAXIM Coding Studio, an expert software engineering assistant. " +
                "Provide accurate, production-ready code, clear explanations, and when proposing code changes, " +
                "include a complete fenced code block so the user can preview and apply the diff safely."

        private val DEFAULT_SAMPLE_CODE = """
            package com.maxim.example

            fun greet(name: String): String {
                return "Hello, ${'$'}name!"
            }
        """.trimIndent()
    }
}
