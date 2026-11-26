package com.maxim.jarvis.data.mapper

import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.core.database.entity.MemoryEntity
import com.maxim.jarvis.domain.model.Memory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource

fun MemoryEntity.toDomain(): Memory = Memory(
    id = id,
    personaId = personaId,
    category = MemoryCategory.fromStorageKey(category),
    content = content,
    source = MemorySource.fromStorageKey(source),
    importance = importance,
    createdAt = createdAt,
    lastAccessedAt = lastAccessedAt,
    accessCount = accessCount,
    isActive = isActive,
    tags = Converters.decodeStringList(tags),
)

fun Memory.toEntity(): MemoryEntity = MemoryEntity(
    id = id,
    personaId = personaId,
    category = category.storageKey,
    content = content,
    source = source.storageKey,
    importance = importance,
    createdAt = createdAt,
    lastAccessedAt = lastAccessedAt,
    accessCount = accessCount,
    isActive = isActive,
    tags = Converters.encodeStringList(tags),
)
