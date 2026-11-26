package com.maxim.jarvis.feature.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.core.voice.SpeechRecognizerManager
import com.maxim.jarvis.core.voice.TextToSpeechManager
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.MessageRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.GetAiResponseUseCase
import com.maxim.jarvis.domain.usecase.SendMessageEvent
import com.maxim.jarvis.domain.usecase.SendMessageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Supported export formats for conversation transcripts.
 */
enum class ChatExportFormat {
    Markdown,
    Json,
}

/**
 * UI state for [ChatDetailScreen].
 */
sealed interface ChatDetailUiState {
    data object Loading : ChatDetailUiState
    data class Success(
        val conversation: Conversation?,
        val messages: List<Message>,
        val providers: List<AiProvider>,
        val models: List<ModelConfig>,
        val settings: AppSettings,
        val customInstructions: String,
        val isGenerating: Boolean,
        val streamingReasoningText: String?,
        val isListening: Boolean,
        val isSpeaking: Boolean,
        val autoSpeakEnabled: Boolean,
    ) : ChatDetailUiState

    data class Error(val message: String) : ChatDetailUiState
}

/**
 * One-off UI events emitted by [ChatViewModel].
 */
sealed interface ChatEvent {
    data class ShowMessage(val message: String) : ChatEvent
    data class ShareText(val title: String, val content: String, val mimeType: String = "text/plain") : ChatEvent
    data class RequestMicrophonePermission(val permissions: List<String>) : ChatEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val conversationRepository: ConversationRepository,
    private val messageRepository: MessageRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val modelConfigRepository: ModelConfigRepository,
    private val settingsRepository: SettingsRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val getAiResponseUseCase: GetAiResponseUseCase,
    private val speechRecognizerManager: SpeechRecognizerManager,
    private val textToSpeechManager: TextToSpeechManager,
    private val permissionManager: PermissionManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val conversationIdFlow = MutableStateFlow(
        savedStateHandle.get<String>(ARG_CONVERSATION_ID).orEmpty(),
    )

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _attachments = MutableStateFlow<List<String>>(emptyList())
    val attachments: StateFlow<List<String>> = _attachments.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    private val _streamingReasoningText = MutableStateFlow<String?>(null)
    private val _autoSpeakOverride = MutableStateFlow<Boolean?>(null)

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ChatEvent> = _events.asSharedFlow()

    private var generationJob: Job? = null

    private val conversationAndMessagesFlow = conversationIdFlow.flatMapLatest { id ->
        if (id.isBlank()) {
            flowOf(null to emptyList())
        } else {
            combine(
                conversationRepository.observeById(id),
                messageRepository.observeByConversationId(id),
            ) { conversation, messages ->
                conversation to messages
            }
        }
    }

    private val metadataFlow = combine(
        aiProviderRepository.observeAll(),
        modelConfigRepository.observeActive(),
        settingsRepository.observeSettings(),
    ) { providers, models, settings ->
        Triple(providers, models, settings)
    }

    private val runtimeFlagsFlow = combine(
        _isGenerating,
        _streamingReasoningText,
        speechRecognizerManager.isListening,
        textToSpeechManager.isSpeaking,
        _autoSpeakOverride,
    ) { generating, reasoning, listening, speaking, autoSpeakOverride ->
        RuntimeFlags(
            isGenerating = generating,
            streamingReasoningText = reasoning,
            isListening = listening,
            isSpeaking = speaking,
            autoSpeakOverride = autoSpeakOverride,
        )
    }

    val uiState: StateFlow<ChatDetailUiState> = combine(
        conversationAndMessagesFlow,
        metadataFlow,
        runtimeFlagsFlow,
    ) { (conversation, messages), (providers, models, settings), flags ->
        val conversationId = conversationIdFlow.value
        val customInstructions = settings.extraPreferences[customInstructionsKey(conversationId)].orEmpty()
        ChatDetailUiState.Success(
            conversation = conversation,
            messages = messages,
            providers = providers,
            models = models,
            settings = settings,
            customInstructions = customInstructions,
            isGenerating = flags.isGenerating,
            streamingReasoningText = flags.streamingReasoningText,
            isListening = flags.isListening,
            isSpeaking = flags.isSpeaking,
            autoSpeakEnabled = flags.autoSpeakOverride ?: settings.autoSpeakResponses,
        ) as ChatDetailUiState
    }
        .flowOn(ioDispatcher)
        .catch { throwable ->
            Timber.e(throwable, "Error observing chat detail state")
            emit(
                ChatDetailUiState.Error(
                    message = throwable.localizedMessage ?: "Failed to load conversation.",
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ChatDetailUiState.Loading,
        )

    init {
        observeSpeechRecognition()
    }

    fun bindConversation(conversationId: String) {
        if (conversationId.isNotBlank() && conversationIdFlow.value != conversationId) {
            conversationIdFlow.value = conversationId
        }
    }

    fun onInputTextChanged(value: String) {
        _inputText.value = value
    }

    fun addAttachment(path: String) {
        val cleaned = path.trim()
        if (cleaned.isNotEmpty() && cleaned !in _attachments.value) {
            _attachments.value = _attachments.value + cleaned
        }
    }

    fun removeAttachment(path: String) {
        _attachments.value = _attachments.value.filterNot { it == path }
    }

    fun sendMessage() {
        val content = _inputText.value.trim()
        val currentAttachments = _attachments.value
        if ((content.isEmpty() && currentAttachments.isEmpty()) || _isGenerating.value) return

        val conversationId = conversationIdFlow.value.ifBlank {
            UUID.randomUUID().toString().also { conversationIdFlow.value = it }
        }

        _inputText.value = ""
        _attachments.value = emptyList()

        generationJob?.cancel()
        generationJob = viewModelScope.launch(ioDispatcher) {
            _isGenerating.value = true
            _streamingReasoningText.value = null
            try {
                val stateSnapshot = uiState.value as? ChatDetailUiState.Success
                val conversation = stateSnapshot?.conversation

                sendMessageUseCase(
                    conversationId = conversationId,
                    content = content,
                    attachmentPaths = currentAttachments,
                    chatMode = conversation?.chatMode,
                    providerIdOverride = conversation?.providerId,
                    modelIdOverride = conversation?.modelId,
                ).collect { event ->
                    when (event) {
                        is SendMessageEvent.UserMessageSaved -> Unit
                        is SendMessageEvent.AssistantMessageStreaming -> {
                            _streamingReasoningText.value = event.reasoningText
                        }
                        is SendMessageEvent.Completed -> {
                            _streamingReasoningText.value = null
                            maybeAutoSpeak(event.assistantMessage.content)
                        }
                        is SendMessageEvent.Failed -> {
                            _streamingReasoningText.value = null
                            _events.emit(ChatEvent.ShowMessage(event.errorMessage))
                        }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Message send failed")
                _events.emit(
                    ChatEvent.ShowMessage(
                        throwable.message ?: "Failed to generate response.",
                    ),
                )
            } finally {
                _isGenerating.value = false
                _streamingReasoningText.value = null
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _isGenerating.value = false
        _streamingReasoningText.value = null
    }

    fun regenerateResponse(targetMessage: Message) {
        if (_isGenerating.value) return
        val conversationId = conversationIdFlow.value
        if (conversationId.isBlank()) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch(ioDispatcher) {
            _isGenerating.value = true
            _streamingReasoningText.value = null

            try {
                val allMessages = messageRepository.getByConversationId(conversationId)
                val targetIndex = allMessages.indexOfFirst { it.id == targetMessage.id }
                val messagesToDelete = if (targetIndex >= 0) {
                    allMessages.subList(targetIndex, allMessages.size)
                } else {
                    emptyList()
                }
                messagesToDelete.forEach { messageRepository.deleteById(it.id) }

                val remainingHistory = messageRepository.getByConversationId(conversationId)
                    .filter { !it.isStreaming && !it.isError }
                if (remainingHistory.isEmpty()) {
                    _events.emit(ChatEvent.ShowMessage("No prompt found to regenerate."))
                    return@launch
                }

                streamAssistantReply(
                    conversationId = conversationId,
                    history = remainingHistory,
                    parentMessageId = remainingHistory.lastOrNull()?.id,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to regenerate response")
                _events.emit(ChatEvent.ShowMessage(throwable.message ?: "Regeneration failed."))
            } finally {
                _isGenerating.value = false
                _streamingReasoningText.value = null
            }
        }
    }

    fun retryFailedMessage(failedMessage: Message) {
        regenerateResponse(failedMessage)
    }

    fun editUserMessage(userMessage: Message, newContent: String) {
        val cleaned = newContent.trim()
        if (cleaned.isEmpty() || _isGenerating.value) return
        val conversationId = conversationIdFlow.value
        if (conversationId.isBlank()) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch(ioDispatcher) {
            _isGenerating.value = true
            _streamingReasoningText.value = null
            try {
                val allMessages = messageRepository.getByConversationId(conversationId)
                val targetIndex = allMessages.indexOfFirst { it.id == userMessage.id }
                if (targetIndex >= 0) {
                    val trailing = allMessages.subList(targetIndex + 1, allMessages.size)
                    trailing.forEach { messageRepository.deleteById(it.id) }
                }

                val updatedUser = userMessage.copy(
                    content = cleaned,
                    timestamp = DateTimeUtil.nowEpochMillis(),
                )
                messageRepository.update(updatedUser)

                val history = messageRepository.getByConversationId(conversationId)
                    .filter { !it.isStreaming && !it.isError }
                streamAssistantReply(
                    conversationId = conversationId,
                    history = history,
                    parentMessageId = updatedUser.id,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to edit and resend message")
                _events.emit(ChatEvent.ShowMessage(throwable.message ?: "Failed to edit message."))
            } finally {
                _isGenerating.value = false
                _streamingReasoningText.value = null
            }
        }
    }

    private suspend fun streamAssistantReply(
        conversationId: String,
        history: List<Message>,
        parentMessageId: String?,
    ) {
        val conversation = conversationRepository.getById(conversationId)
        val settings = settingsRepository.getSettings()
        val customInstructions = settings.extraPreferences[customInstructionsKey(conversationId)].orEmpty()
        val chatMode = conversation?.chatMode ?: settings.preferredChatMode

        var assistantMessage = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = Role.Assistant,
            content = "",
            timestamp = DateTimeUtil.nowEpochMillis(),
            isStreaming = true,
            parentMessageId = parentMessageId,
        )
        messageRepository.insert(assistantMessage)

        val contentBuffer = StringBuilder()
        var completed = false

        getAiResponseUseCase(
            messages = history,
            systemPrompt = customInstructions,
            chatMode = chatMode,
            providerIdOverride = conversation?.providerId,
            modelIdOverride = conversation?.modelId,
        ).collect { chunk ->
            when (chunk) {
                is AiStreamChunk.Started -> {
                    assistantMessage = assistantMessage.copy(
                        providerId = chunk.providerId,
                        modelUsed = chunk.modelId,
                    )
                }
                is AiStreamChunk.ContentDelta -> {
                    contentBuffer.append(chunk.text)
                    assistantMessage = assistantMessage.copy(content = contentBuffer.toString())
                    messageRepository.update(assistantMessage)
                }
                is AiStreamChunk.ReasoningDelta -> {
                    _streamingReasoningText.value = (_streamingReasoningText.value.orEmpty()) + chunk.text
                }
                is AiStreamChunk.ToolCallReceived -> {
                    assistantMessage = assistantMessage.copy(
                        toolCallName = chunk.toolCall.name,
                        toolCallArgs = chunk.toolCall.argumentsJson,
                    )
                }
                is AiStreamChunk.Completed -> {
                    val finalContent = chunk.fullContent.ifEmpty { contentBuffer.toString() }
                    assistantMessage = assistantMessage.copy(
                        content = finalContent,
                        isStreaming = false,
                        isError = false,
                        modelUsed = chunk.modelUsed,
                        providerId = chunk.providerId,
                        tokenCount = chunk.totalTokens,
                        generationTimeMs = chunk.generationTimeMs,
                        emotion = chunk.detectedEmotion,
                    )
                    messageRepository.update(assistantMessage)
                    completed = true
                    maybeAutoSpeak(finalContent)
                }
                is AiStreamChunk.Error -> {
                    assistantMessage = assistantMessage.copy(
                        content = contentBuffer.toString().ifBlank { chunk.message },
                        isStreaming = false,
                        isError = true,
                    )
                    messageRepository.update(assistantMessage)
                    completed = true
                    _events.emit(ChatEvent.ShowMessage(chunk.message))
                }
            }
        }

        if (!completed) {
            assistantMessage = assistantMessage.copy(
                content = contentBuffer.toString(),
                isStreaming = false,
            )
            messageRepository.update(assistantMessage)
        }
    }

    fun selectChatMode(chatMode: ChatMode) {
        val conversationId = conversationIdFlow.value
        if (conversationId.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            val existing = conversationRepository.getById(conversationId) ?: return@launch
            conversationRepository.update(
                existing.copy(
                    chatMode = chatMode,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                ),
            )
        }
    }

    fun selectProviderAndModel(providerId: String?, modelId: String?) {
        val conversationId = conversationIdFlow.value
        if (conversationId.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            val existing = conversationRepository.getById(conversationId) ?: return@launch
            conversationRepository.update(
                existing.copy(
                    providerId = providerId,
                    modelId = modelId,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                ),
            )
        }
    }

    fun updateCustomInstructions(instructions: String) {
        val conversationId = conversationIdFlow.value
        if (conversationId.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            val key = customInstructionsKey(conversationId)
            val cleaned = instructions.trim()
            settingsRepository.updateSettings { current ->
                val updatedMap = current.extraPreferences.toMutableMap()
                if (cleaned.isEmpty()) {
                    updatedMap.remove(key)
                } else {
                    updatedMap[key] = cleaned
                }
                current.copy(
                    extraPreferences = updatedMap,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
            _events.emit(ChatEvent.ShowMessage("Chat instructions updated"))
        }
    }

    fun toggleAutoSpeak() {
        viewModelScope.launch(ioDispatcher) {
            val currentState = uiState.value as? ChatDetailUiState.Success
            val nextValue = !(currentState?.autoSpeakEnabled ?: false)
            _autoSpeakOverride.value = nextValue
            if (!nextValue) {
                textToSpeechManager.stop()
            }
            settingsRepository.updateSettings { settings ->
                settings.copy(
                    autoSpeakResponses = nextValue,
                    updatedAt = DateTimeUtil.nowEpochMillis(),
                )
            }
        }
    }

    fun speakMessage(text: String) {
        viewModelScope.launch(ioDispatcher) {
            val settings = settingsRepository.getSettings()
            textToSpeechManager.speak(
                text = text,
                voiceConfig = settings.toVoiceConfig(),
            )
        }
    }

    fun stopSpeaking() {
        textToSpeechManager.stop()
    }

    fun toggleVoiceInput() {
        if (speechRecognizerManager.isListening.value) {
            speechRecognizerManager.stopListening()
            return
        }
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            val runtimePerms = permissionManager.getRuntimePermissions(MaximPermission.Microphone)
            viewModelScope.launch {
                _events.emit(ChatEvent.RequestMicrophonePermission(runtimePerms))
            }
            return
        }
        speechRecognizerManager.startListening()
    }

    fun onMicrophonePermissionResult(granted: Boolean) {
        if (granted) {
            speechRecognizerManager.startListening()
        } else {
            viewModelScope.launch {
                _events.emit(ChatEvent.ShowMessage("Microphone permission is required for voice input."))
            }
        }
    }

    fun exportConversation(format: ChatExportFormat) {
        val state = uiState.value as? ChatDetailUiState.Success ?: return
        val conversation = state.conversation ?: return
        val exported = buildExportContent(
            conversation = conversation,
            messages = state.messages,
            format = format,
        )
        val mimeType = when (format) {
            ChatExportFormat.Markdown -> "text/markdown"
            ChatExportFormat.Json -> "application/json"
        }
        viewModelScope.launch {
            _events.emit(
                ChatEvent.ShareText(
                    title = conversation.title,
                    content = exported,
                    mimeType = mimeType,
                ),
            )
        }
    }

    internal fun buildExportContent(
        conversation: Conversation,
        messages: List<Message>,
        format: ChatExportFormat,
    ): String = when (format) {
        ChatExportFormat.Markdown -> buildString {
            appendLine("# ${conversation.title}")
            appendLine()
            appendLine("- **Mode:** ${conversation.chatMode.displayName}")
            if (!conversation.modelId.isNullOrBlank()) {
                appendLine("- **Model:** ${conversation.modelId}")
            }
            appendLine("- **Exported:** ${DateTimeUtil.formatDateTime(DateTimeUtil.nowEpochMillis())}")
            appendLine()
            appendLine("---")
            appendLine()
            messages.forEach { msg ->
                val sender = when (msg.role) {
                    Role.User -> "User"
                    Role.Assistant -> "MAXIM"
                    Role.System -> "System"
                    Role.Tool -> "Tool"
                }
                appendLine("### $sender (${DateTimeUtil.formatTime(msg.timestamp)})")
                appendLine()
                appendLine(msg.content)
                appendLine()
            }
        }.trim()

        ChatExportFormat.Json -> buildString {
            appendLine("{")
            appendLine("  \"conversationId\": \"${escapeJson(conversation.id)}\",")
            appendLine("  \"title\": \"${escapeJson(conversation.title)}\",")
            appendLine("  \"chatMode\": \"${escapeJson(conversation.chatMode.storageKey)}\",")
            if (!conversation.modelId.isNullOrBlank()) {
                appendLine("  \"modelId\": \"${escapeJson(conversation.modelId.orEmpty())}\",")
            }
            appendLine("  \"createdAt\": ${conversation.createdAt},")
            appendLine("  \"updatedAt\": ${conversation.updatedAt},")
            appendLine("  \"messages\": [")
            messages.forEachIndexed { index, msg ->
                appendLine("    {")
                appendLine("      \"id\": \"${escapeJson(msg.id)}\",")
                appendLine("      \"role\": \"${escapeJson(msg.role.storageKey)}\",")
                appendLine("      \"content\": \"${escapeJson(msg.content)}\",")
                if (!msg.modelUsed.isNullOrBlank()) {
                    appendLine("      \"modelUsed\": \"${escapeJson(msg.modelUsed.orEmpty())}\",")
                }
                appendLine("      \"timestamp\": ${msg.timestamp}")
                val comma = if (index < messages.lastIndex) "," else ""
                appendLine("    }$comma")
            }
            appendLine("  ]")
            append("}")
        }
    }

    private fun escapeJson(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun observeSpeechRecognition() {
        viewModelScope.launch {
            speechRecognizerManager.recognizedText.collect { recognized ->
                if (recognized.isNotBlank()) {
                    val prefix = _inputText.value.trimEnd()
                    _inputText.value = if (prefix.isEmpty()) recognized else "$prefix $recognized"
                }
            }
        }
        viewModelScope.launch {
            speechRecognizerManager.error.collect { errorMsg ->
                _events.emit(ChatEvent.ShowMessage(errorMsg))
            }
        }
    }

    private suspend fun maybeAutoSpeak(text: String) {
        val state = uiState.value as? ChatDetailUiState.Success ?: return
        if (state.autoSpeakEnabled && text.isNotBlank()) {
            textToSpeechManager.speak(
                text = text,
                voiceConfig = state.settings.toVoiceConfig(),
            )
        }
    }

    private fun customInstructionsKey(conversationId: String): String =
        "chat_instructions_$conversationId"

    private data class RuntimeFlags(
        val isGenerating: Boolean,
        val streamingReasoningText: String?,
        val isListening: Boolean,
        val isSpeaking: Boolean,
        val autoSpeakOverride: Boolean?,
    )

    companion object {
        const val ARG_CONVERSATION_ID = "conversationId"
    }
}
