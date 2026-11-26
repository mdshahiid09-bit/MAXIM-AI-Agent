package com.maxim.jarvis.domain.usecase

import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.UserProfile
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.MessageRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import java.util.UUID
import javax.inject.Inject

/**
 * Lifecycle events emitted while sending a user prompt, streaming the assistant reply,
 * and persisting conversation state.
 */
sealed interface SendMessageEvent {
    data class UserMessageSaved(
        val conversation: Conversation,
        val userMessage: Message,
    ) : SendMessageEvent

    data class AssistantMessageStreaming(
        val assistantMessage: Message,
        val reasoningText: String? = null,
    ) : SendMessageEvent

    data class Completed(
        val userMessage: Message,
        val assistantMessage: Message,
    ) : SendMessageEvent

    data class Failed(
        val userMessage: Message?,
        val assistantMessage: Message?,
        val errorMessage: String,
        val throwable: Throwable? = null,
    ) : SendMessageEvent
}

/**
 * End-to-end chat orchestration use case:
 * 1. Persists the outgoing user message and updates/creates the conversation thread.
 * 2. Gathers active persona instructions, user profile context, and long-term memories.
 * 3. Streams the AI response via [GetAiResponseUseCase] while persisting the final assistant reply.
 */
class SendMessageUseCase @Inject constructor(
    private val conversationRepository: ConversationRepository,
    private val messageRepository: MessageRepository,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    private val searchMemoryUseCase: SearchMemoryUseCase,
    private val getAiResponseUseCase: GetAiResponseUseCase,
) {

    operator fun invoke(
        conversationId: String,
        content: String,
        attachmentPaths: List<String> = emptyList(),
        chatMode: ChatMode? = null,
        providerIdOverride: String? = null,
        modelIdOverride: String? = null,
        parentMessageId: String? = null,
    ): Flow<SendMessageEvent> = flow {
        val trimmedContent = content.trim()
        if (trimmedContent.isEmpty() && attachmentPaths.isEmpty()) {
            emit(
                SendMessageEvent.Failed(
                    userMessage = null,
                    assistantMessage = null,
                    errorMessage = "Message content cannot be empty.",
                ),
            )
            return@flow
        }

        val nowMs = Clock.System.now().toEpochMilliseconds()
        val settings = settingsRepository.getSettings()
        val userProfile = settingsRepository.getUserProfile()

        val existingConversation = conversationRepository.getById(conversationId)
        val effectiveMode = chatMode ?: existingConversation?.chatMode ?: settings.preferredChatMode
        val activePersona = resolveActivePersona(
            preferredPersonaId = existingConversation?.personaId ?: settings.activePersonaId,
        )

        val conversation = ensureConversationExists(
            conversationId = conversationId,
            existing = existingConversation,
            firstPrompt = trimmedContent,
            effectiveMode = effectiveMode,
            personaId = activePersona?.id,
            providerId = providerIdOverride ?: existingConversation?.providerId,
            modelId = modelIdOverride ?: existingConversation?.modelId,
            nowMs = nowMs,
        )

        val resolvedParentId = parentMessageId
            ?: messageRepository.getLastMessage(conversation.id)?.id

        val userMessage = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversation.id,
            role = Role.User,
            content = trimmedContent,
            timestamp = nowMs,
            attachmentPaths = attachmentPaths,
            parentMessageId = resolvedParentId,
        )
        messageRepository.insert(userMessage)

        val updatedPreview = buildPreview(trimmedContent, attachmentPaths)
        val preReplyCount = messageRepository.getMessageCount(conversation.id)
        val preReplyTokens = messageRepository.getTotalTokenCount(conversation.id)
        conversationRepository.updateStats(
            id = conversation.id,
            lastMessagePreview = updatedPreview,
            messageCount = preReplyCount,
            tokenCount = preReplyTokens,
            updatedAt = nowMs,
        )

        emit(SendMessageEvent.UserMessageSaved(conversation = conversation, userMessage = userMessage))

        val memoryContext = if (settings.memoryEnabled && trimmedContent.isNotEmpty()) {
            searchMemoryUseCase.formatContextBlock(
                query = trimmedContent,
                personaId = activePersona?.id,
                limit = MAX_MEMORY_CONTEXT_ITEMS,
            )
        } else {
            ""
        }

        val historyMessages = messageRepository.getByConversationId(conversation.id)
            .filter { !it.isStreaming && !it.isError }
            .takeLast(settings.maxContextMessages.coerceAtLeast(1))

        val systemPrompt = buildSystemPrompt(
            persona = activePersona,
            userProfile = userProfile,
            settings = settings,
            chatMode = effectiveMode,
            memoryContext = memoryContext,
        )

        var assistantMessage = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversation.id,
            role = Role.Assistant,
            content = "",
            timestamp = Clock.System.now().toEpochMilliseconds(),
            isStreaming = true,
            parentMessageId = userMessage.id,
        )
        messageRepository.insert(assistantMessage)

        val contentBuffer = StringBuilder()
        val reasoningBuffer = StringBuilder()
        var completed = false

        try {
            getAiResponseUseCase(
                messages = historyMessages,
                systemPrompt = systemPrompt,
                chatMode = effectiveMode,
                providerIdOverride = providerIdOverride ?: conversation.providerId,
                modelIdOverride = modelIdOverride ?: conversation.modelId,
            ).collect { chunk ->
                when (chunk) {
                    is AiStreamChunk.Started -> {
                        assistantMessage = assistantMessage.copy(
                            providerId = chunk.providerId,
                            modelUsed = chunk.modelId,
                        )
                        emit(SendMessageEvent.AssistantMessageStreaming(assistantMessage))
                    }

                    is AiStreamChunk.ContentDelta -> {
                        contentBuffer.append(chunk.text)
                        assistantMessage = assistantMessage.copy(content = contentBuffer.toString())
                        emit(
                            SendMessageEvent.AssistantMessageStreaming(
                                assistantMessage = assistantMessage,
                                reasoningText = reasoningBuffer.toString().ifEmpty { null },
                            ),
                        )
                    }

                    is AiStreamChunk.ReasoningDelta -> {
                        reasoningBuffer.append(chunk.text)
                        emit(
                            SendMessageEvent.AssistantMessageStreaming(
                                assistantMessage = assistantMessage,
                                reasoningText = reasoningBuffer.toString(),
                            ),
                        )
                    }

                    is AiStreamChunk.ToolCallReceived -> {
                        assistantMessage = assistantMessage.copy(
                            toolCallName = chunk.toolCall.name,
                            toolCallArgs = chunk.toolCall.argumentsJson,
                        )
                    }

                    is AiStreamChunk.Completed -> {
                        val finalContent = chunk.fullContent.ifEmpty { contentBuffer.toString() }
                        val finishedAt = Clock.System.now().toEpochMilliseconds()
                        val elapsed = chunk.generationTimeMs.takeIf { it > 0L }
                            ?: (finishedAt - assistantMessage.timestamp).coerceAtLeast(0L)

                        assistantMessage = assistantMessage.copy(
                            content = finalContent,
                            isStreaming = false,
                            isError = false,
                            modelUsed = chunk.modelUsed,
                            providerId = chunk.providerId,
                            tokenCount = chunk.totalTokens,
                            generationTimeMs = elapsed,
                            emotion = chunk.detectedEmotion,
                        )
                        messageRepository.update(assistantMessage)

                        val finalCount = messageRepository.getMessageCount(conversation.id)
                        val finalTokens = messageRepository.getTotalTokenCount(conversation.id)
                        conversationRepository.updateStats(
                            id = conversation.id,
                            lastMessagePreview = buildPreview(finalContent, emptyList()),
                            messageCount = finalCount,
                            tokenCount = finalTokens,
                            updatedAt = finishedAt,
                        )

                        completed = true
                        emit(
                            SendMessageEvent.Completed(
                                userMessage = userMessage,
                                assistantMessage = assistantMessage,
                            ),
                        )
                    }

                    is AiStreamChunk.Error -> {
                        val failedContent = contentBuffer.toString().ifBlank { chunk.message }
                        assistantMessage = assistantMessage.copy(
                            content = failedContent,
                            isStreaming = false,
                            isError = true,
                        )
                        messageRepository.update(assistantMessage)
                        completed = true
                        emit(
                            SendMessageEvent.Failed(
                                userMessage = userMessage,
                                assistantMessage = assistantMessage,
                                errorMessage = chunk.message,
                                throwable = chunk.throwable,
                            ),
                        )
                    }
                }
            }

            if (!completed) {
                val finalContent = contentBuffer.toString()
                assistantMessage = assistantMessage.copy(
                    content = finalContent,
                    isStreaming = false,
                )
                messageRepository.update(assistantMessage)
                emit(SendMessageEvent.Completed(userMessage = userMessage, assistantMessage = assistantMessage))
            }
        } catch (cancellation: CancellationException) {
            withContext(NonCancellable) {
                val partial = contentBuffer.toString()
                assistantMessage = assistantMessage.copy(
                    content = partial,
                    isStreaming = false,
                )
                messageRepository.update(assistantMessage)
            }
            throw cancellation
        } catch (throwable: Throwable) {
            val errorMsg = throwable.message ?: "Failed to generate AI response"
            assistantMessage = assistantMessage.copy(
                content = contentBuffer.toString().ifBlank { errorMsg },
                isStreaming = false,
                isError = true,
            )
            messageRepository.update(assistantMessage)
            emit(
                SendMessageEvent.Failed(
                    userMessage = userMessage,
                    assistantMessage = assistantMessage,
                    errorMessage = errorMsg,
                    throwable = throwable,
                ),
            )
        }
    }

    private suspend fun ensureConversationExists(
        conversationId: String,
        existing: Conversation?,
        firstPrompt: String,
        effectiveMode: ChatMode,
        personaId: String?,
        providerId: String?,
        modelId: String?,
        nowMs: Long,
    ): Conversation {
        if (existing != null) {
            val shouldUpdateTitle = existing.title.isBlank() ||
                existing.title.equals(DEFAULT_NEW_CHAT_TITLE, ignoreCase = true)
            return if (shouldUpdateTitle || existing.chatMode != effectiveMode) {
                val updated = existing.copy(
                    title = if (shouldUpdateTitle) deriveTitle(firstPrompt) else existing.title,
                    chatMode = effectiveMode,
                    updatedAt = nowMs,
                )
                conversationRepository.update(updated)
                updated
            } else {
                existing
            }
        }

        val created = Conversation(
            id = conversationId,
            title = deriveTitle(firstPrompt),
            createdAt = nowMs,
            updatedAt = nowMs,
            lastMessagePreview = buildPreview(firstPrompt, emptyList()),
            personaId = personaId,
            modelId = modelId,
            providerId = providerId,
            chatMode = effectiveMode,
        )
        conversationRepository.insert(created)
        return created
    }

    private suspend fun resolveActivePersona(preferredPersonaId: String?): Persona? {
        if (!preferredPersonaId.isNullOrBlank()) {
            personaRepository.getPersonaWithInstructions(preferredPersonaId)?.let { return it }
            personaRepository.getById(preferredPersonaId)?.let { return it }
        }
        return personaRepository.getActive()
            ?.let { persona -> personaRepository.getPersonaWithInstructions(persona.id) ?: persona }
            ?: personaRepository.getDefault()
    }

    private fun buildSystemPrompt(
        persona: Persona?,
        userProfile: UserProfile,
        settings: AppSettings,
        chatMode: ChatMode,
        memoryContext: String,
    ): String = buildString {
        if (persona != null) {
            appendLine("Persona: ${persona.displayName}")
            if (persona.systemPrompt.isNotBlank()) {
                appendLine(persona.systemPrompt.trim())
            }
            if (persona.personality.isNotBlank()) {
                appendLine("Personality traits: ${persona.personality.trim()}")
            }
            appendLine(
                "Response style: ${persona.responseStyle.displayName}; " +
                    "Energy level: ${persona.energyLevel.displayName}.",
            )
            if (persona.customInstructions.isNotBlank()) {
                appendLine(persona.customInstructions.trim())
            }
            val enabledInstructions = persona.instructions
                .filter { it.isEnabled }
                .sortedByDescending { it.priority }
            if (enabledInstructions.isNotEmpty()) {
                appendLine("Modular Persona Instructions:")
                enabledInstructions.forEach { item ->
                    appendLine("- [${item.category.storageKey}] ${item.title}: ${item.instruction}")
                }
            }
        } else {
            appendLine(DEFAULT_SYSTEM_PROMPT)
        }

        appendLine()
        appendLine("Active Chat Mode: ${chatMode.displayName} — ${chatMode.description}")

        val userName = userProfile.preferredName.ifBlank { settings.userName }
        if (userName.isNotBlank() && !userName.equals("User", ignoreCase = true)) {
            appendLine("User name: $userName")
        }
        if (userProfile.occupation.isNotBlank()) {
            appendLine("User occupation: ${userProfile.occupation}")
        }
        if (userProfile.interests.isNotEmpty()) {
            appendLine("User interests: ${userProfile.interests.joinToString(", ")}")
        }

        if (memoryContext.isNotBlank()) {
            appendLine()
            appendLine(memoryContext)
        }
    }.trim()

    private fun deriveTitle(prompt: String): String {
        val cleaned = prompt.replace(WHITESPACE_REGEX, " ").trim()
        if (cleaned.isEmpty()) return "Attachment Conversation"
        return if (cleaned.length <= MAX_TITLE_LENGTH) {
            cleaned
        } else {
            cleaned.take(MAX_TITLE_LENGTH - 3).trimEnd() + "..."
        }
    }

    private fun buildPreview(content: String, attachments: List<String>): String {
        val cleaned = content.replace(WHITESPACE_REGEX, " ").trim()
        if (cleaned.isNotEmpty()) {
            return if (cleaned.length <= MAX_PREVIEW_LENGTH) {
                cleaned
            } else {
                cleaned.take(MAX_PREVIEW_LENGTH - 3).trimEnd() + "..."
            }
        }
        return if (attachments.size == 1) "1 attachment" else "${attachments.size} attachments"
    }

    companion object {
        private const val DEFAULT_NEW_CHAT_TITLE = "New Chat"
        private const val DEFAULT_SYSTEM_PROMPT =
            "You are MAXIM, a capable, concise, and proactive personal AI assistant."
        private const val MAX_TITLE_LENGTH = 60
        private const val MAX_PREVIEW_LENGTH = 140
        private const val MAX_MEMORY_CONTEXT_ITEMS = 12
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
