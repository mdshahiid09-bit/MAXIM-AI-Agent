package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.entity.ConversationEntity
import com.maxim.jarvis.core.database.relation.ConversationWithMessages
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.model.Message

fun ConversationEntity.toDomain(messages: List<Message> = emptyList()): Conversation = Conversation(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastMessagePreview = lastMessagePreview,
    personaId = personaId,
    modelId = modelId,
    providerId = providerId,
    isPinned = isPinned,
    isArchived = isArchived,
    chatMode = ChatMode.fromStorageKey(chatMode),
    messageCount = messageCount,
    tokenCount = tokenCount,
    messages = messages,
)

fun ConversationWithMessages.toDomain(): Conversation = conversation.toDomain(
    messages = messages
        .sortedBy { it.timestamp }
        .map { it.toDomain() },
)

fun Conversation.toEntity(): ConversationEntity = ConversationEntity(
    id = id,
    title = title,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastMessagePreview = lastMessagePreview,
    personaId = personaId,
    modelId = modelId,
    providerId = providerId,
    isPinned = isPinned,
    isArchived = isArchived,
    chatMode = chatMode.storageKey,
    messageCount = messageCount,
    tokenCount = tokenCount,
)
