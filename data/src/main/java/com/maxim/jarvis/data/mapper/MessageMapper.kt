package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.core.database.entity.MessageEntity
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Role

fun MessageEntity.toDomain(): Message = Message(
    id = id,
    conversationId = conversationId,
    role = Role.fromStorageKey(role),
    content = content,
    timestamp = timestamp,
    isStreaming = isStreaming,
    isError = isError,
    attachmentPaths = Converters.decodeStringList(attachmentPaths),
    modelUsed = modelUsed,
    tokenCount = tokenCount,
    generationTimeMs = generationTimeMs,
    parentMessageId = parentMessageId,
)

fun Message.toEntity(): MessageEntity = MessageEntity(
    id = id,
    conversationId = conversationId,
    role = role.storageKey,
    content = content,
    timestamp = timestamp,
    isStreaming = isStreaming,
    isError = isError,
    attachmentPaths = Converters.encodeStringList(attachmentPaths),
    modelUsed = modelUsed,
    tokenCount = tokenCount,
    generationTimeMs = generationTimeMs,
    parentMessageId = parentMessageId,
)
