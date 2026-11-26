package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.Message
import kotlinx.coroutines.flow.Flow

/**
 * Contract for persisting, querying, and streaming individual chat messages.
 */
interface MessageRepository {

    fun observeByConversationId(conversationId: String): Flow<List<Message>>

    suspend fun getByConversationId(conversationId: String): List<Message>

    fun observeById(id: String): Flow<Message?>

    suspend fun getById(id: String): Message?

    suspend fun getLastMessage(conversationId: String): Message?

    fun observeLastMessage(conversationId: String): Flow<Message?>

    fun observeChildren(parentMessageId: String): Flow<List<Message>>

    fun searchInConversation(conversationId: String, query: String): Flow<List<Message>>

    suspend fun getMessageCount(conversationId: String): Int

    suspend fun getTotalTokenCount(conversationId: String): Int

    suspend fun insert(message: Message)

    suspend fun insertAll(messages: List<Message>)

    suspend fun update(message: Message)

    suspend fun delete(message: Message)

    suspend fun deleteById(id: String)

    suspend fun deleteByConversationId(conversationId: String)

    suspend fun deleteAll()
}
