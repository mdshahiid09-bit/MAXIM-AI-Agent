package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.ConversationDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.repository.ConversationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationRepositoryImpl @Inject constructor(
    private val conversationDao: ConversationDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ConversationRepository {

    override fun observeAll(): Flow<List<Conversation>> =
        conversationDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeActive(): Flow<List<Conversation>> =
        conversationDao.getActive()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observePinned(): Flow<List<Conversation>> =
        conversationDao.getPinned()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeArchived(): Flow<List<Conversation>> =
        conversationDao.getArchived()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeById(id: String): Flow<Conversation?> =
        conversationDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): Conversation? = withContext(ioDispatcher) {
        conversationDao.getByIdOnce(id)?.toDomain()
    }

    override fun observeByChatMode(chatMode: ChatMode): Flow<List<Conversation>> =
        conversationDao.getByChatMode(chatMode.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun search(query: String): Flow<List<Conversation>> =
        conversationDao.search(query.trim())
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeWithMessages(id: String): Flow<Conversation?> =
        conversationDao.getConversationWithMessages(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getWithMessages(id: String): Conversation? = withContext(ioDispatcher) {
        conversationDao.getConversationWithMessagesOnce(id)?.toDomain()
    }

    override fun observeAllWithMessages(): Flow<List<Conversation>> =
        conversationDao.getAllWithMessages()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun insert(conversation: Conversation) = withContext(ioDispatcher) {
        conversationDao.insert(conversation.toEntity())
    }

    override suspend fun insertAll(conversations: List<Conversation>) = withContext(ioDispatcher) {
        conversationDao.insertAll(conversations.map { it.toEntity() })
    }

    override suspend fun update(conversation: Conversation) = withContext(ioDispatcher) {
        conversationDao.update(conversation.toEntity())
    }

    override suspend fun delete(conversation: Conversation) = withContext(ioDispatcher) {
        conversationDao.delete(conversation.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        conversationDao.deleteById(id)
    }

    override suspend fun updatePinStatus(id: String, isPinned: Boolean, updatedAt: Long) =
        withContext(ioDispatcher) {
            conversationDao.updatePinStatus(id = id, isPinned = isPinned, updatedAt = updatedAt)
        }

    override suspend fun updateArchiveStatus(id: String, isArchived: Boolean, updatedAt: Long) =
        withContext(ioDispatcher) {
            conversationDao.updateArchiveStatus(
                id = id,
                isArchived = isArchived,
                updatedAt = updatedAt,
            )
        }

    override suspend fun updateStats(
        id: String,
        lastMessagePreview: String?,
        messageCount: Int,
        tokenCount: Int,
        updatedAt: Long,
    ) = withContext(ioDispatcher) {
        conversationDao.updateStats(
            id = id,
            lastMessagePreview = lastMessagePreview,
            messageCount = messageCount,
            tokenCount = tokenCount,
            updatedAt = updatedAt,
        )
    }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        conversationDao.deleteAll()
    }
}
