package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.MessageDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.repository.MessageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessageRepositoryImpl @Inject constructor(
    private val messageDao: MessageDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MessageRepository {

    override fun observeByConversationId(conversationId: String): Flow<List<Message>> =
        messageDao.getByConversationId(conversationId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getByConversationId(conversationId: String): List<Message> =
        withContext(ioDispatcher) {
            messageDao.getByConversationIdOnce(conversationId).map { it.toDomain() }
        }

    override fun observeById(id: String): Flow<Message?> =
        messageDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): Message? = withContext(ioDispatcher) {
        messageDao.getByIdOnce(id)?.toDomain()
    }

    override suspend fun getLastMessage(conversationId: String): Message? =
        withContext(ioDispatcher) {
            messageDao.getLastMessage(conversationId)?.toDomain()
        }

    override fun observeLastMessage(conversationId: String): Flow<Message?> =
        messageDao.observeLastMessage(conversationId)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override fun observeChildren(parentMessageId: String): Flow<List<Message>> =
        messageDao.getChildren(parentMessageId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun searchInConversation(conversationId: String, query: String): Flow<List<Message>> =
        messageDao.searchInConversation(conversationId, query.trim())
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getMessageCount(conversationId: String): Int =
        withContext(ioDispatcher) {
            messageDao.getMessageCount(conversationId)
        }

    override suspend fun getTotalTokenCount(conversationId: String): Int =
        withContext(ioDispatcher) {
            messageDao.getTotalTokenCount(conversationId)
        }

    override suspend fun insert(message: Message) = withContext(ioDispatcher) {
        messageDao.insert(message.toEntity())
    }

    override suspend fun insertAll(messages: List<Message>) = withContext(ioDispatcher) {
        messageDao.insertAll(messages.map { it.toEntity() })
    }

    override suspend fun update(message: Message) = withContext(ioDispatcher) {
        messageDao.update(message.toEntity())
    }

    override suspend fun delete(message: Message) = withContext(ioDispatcher) {
        messageDao.delete(message.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        messageDao.deleteById(id)
    }

    override suspend fun deleteByConversationId(conversationId: String) =
        withContext(ioDispatcher) {
            messageDao.deleteByConversationId(conversationId)
        }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        messageDao.deleteAll()
    }
}
