package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing conversation threads, search, pinning, archiving, and message aggregates.
 */
interface ConversationRepository {

    fun observeAll(): Flow<List<Conversation>>

    fun observeActive(): Flow<List<Conversation>>

    fun observePinned(): Flow<List<Conversation>>

    fun observeArchived(): Flow<List<Conversation>>

    fun observeById(id: String): Flow<Conversation?>

    suspend fun getById(id: String): Conversation?

    fun observeByChatMode(chatMode: ChatMode): Flow<List<Conversation>>

    fun search(query: String): Flow<List<Conversation>>

    fun observeWithMessages(id: String): Flow<Conversation?>

    suspend fun getWithMessages(id: String): Conversation?

    fun observeAllWithMessages(): Flow<List<Conversation>>

    suspend fun insert(conversation: Conversation)

    suspend fun insertAll(conversations: List<Conversation>)

    suspend fun update(conversation: Conversation)

    suspend fun delete(conversation: Conversation)

    suspend fun deleteById(id: String)

    suspend fun updatePinStatus(id: String, isPinned: Boolean, updatedAt: Long)

    suspend fun updateArchiveStatus(id: String, isArchived: Boolean, updatedAt: Long)

    suspend fun updateStats(
        id: String,
        lastMessagePreview: String?,
        messageCount: Int,
        tokenCount: Int,
        updatedAt: Long,
    )

    suspend fun deleteAll()
}
