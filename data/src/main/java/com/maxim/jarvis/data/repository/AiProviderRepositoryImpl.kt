package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.AiProviderDao
import com.maxim.jarvis.core.database.entity.AiProviderEntity
import com.maxim.jarvis.core.security.SecureStorage
import com.maxim.jarvis.data.datasource.remote.AiRemoteDataSource
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.repository.AiCompletionRequest
import com.maxim.jarvis.domain.repository.AiCompletionResponse
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.repository.ProviderConnectionResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiProviderRepositoryImpl @Inject constructor(
    private val aiProviderDao: AiProviderDao,
    private val secureStorage: SecureStorage,
    private val aiRemoteDataSource: AiRemoteDataSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AiProviderRepository {

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    override fun observeAll(): Flow<List<AiProvider>> =
        combine(
            aiProviderDao.getAll().onStart { ensureSeeded() },
            secureStorage.storedProviderIds,
        ) { entities, storedIds ->
            entities.map { entity ->
                entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
            }
        }.flowOn(ioDispatcher)

    override suspend fun getAll(): List<AiProvider> = withContext(ioDispatcher) {
        ensureSeeded()
        val storedIds = secureStorage.getStoredProviderIds()
        aiProviderDao.getAllOnce().map { entity ->
            entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
        }
    }

    override fun observeById(id: String): Flow<AiProvider?> =
        combine(
            aiProviderDao.getById(id).onStart { ensureSeeded() },
            secureStorage.storedProviderIds,
        ) { entity, storedIds ->
            entity?.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
        }.flowOn(ioDispatcher)

    override suspend fun getById(id: String): AiProvider? = withContext(ioDispatcher) {
        ensureSeeded()
        val entity = aiProviderDao.getByIdOnce(id) ?: return@withContext null
        val storedIds = secureStorage.getStoredProviderIds()
        entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
    }

    override fun observeActive(): Flow<List<AiProvider>> =
        combine(
            aiProviderDao.getActive().onStart { ensureSeeded() },
            secureStorage.storedProviderIds,
        ) { entities, storedIds ->
            entities.map { entity ->
                entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
            }
        }.flowOn(ioDispatcher)

    override fun observeConnected(): Flow<List<AiProvider>> =
        combine(
            aiProviderDao.getConnected().onStart { ensureSeeded() },
            secureStorage.storedProviderIds,
        ) { entities, storedIds ->
            entities.map { entity ->
                entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
            }
        }.flowOn(ioDispatcher)

    override fun observeByType(type: ProviderType): Flow<List<AiProvider>> =
        combine(
            aiProviderDao.getByType(type.storageKey).onStart { ensureSeeded() },
            secureStorage.storedProviderIds,
        ) { entities, storedIds ->
            entities.map { entity ->
                entity.toDomain(hasApiKey = hasStoredKey(entity, storedIds))
            }
        }.flowOn(ioDispatcher)

    override suspend fun insert(provider: AiProvider) = withContext(ioDispatcher) {
        aiProviderDao.insert(provider.toEntity())
    }

    override suspend fun insertAll(providers: List<AiProvider>) = withContext(ioDispatcher) {
        aiProviderDao.insertAll(providers.map { it.toEntity() })
    }

    override suspend fun update(provider: AiProvider) = withContext(ioDispatcher) {
        aiProviderDao.update(provider.toEntity())
    }

    override suspend fun delete(provider: AiProvider) = withContext(ioDispatcher) {
        secureStorage.deleteApiKey(provider.id)
        aiProviderDao.delete(provider.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        secureStorage.deleteApiKey(id)
        aiProviderDao.deleteById(id)
    }

    override suspend fun updateConnectionStatus(
        id: String,
        isConnected: Boolean,
        lastTestedAt: Long,
        errorMessage: String?,
    ) = withContext(ioDispatcher) {
        aiProviderDao.updateConnectionStatus(
            id = id,
            isConnected = isConnected,
            lastTestedAt = lastTestedAt,
            errorMessage = errorMessage,
        )
    }

    override suspend fun updateRateLimit(
        id: String,
        rateLimitRemaining: Int?,
        rateLimitResetAt: Long?,
    ) = withContext(ioDispatcher) {
        aiProviderDao.updateRateLimit(
            id = id,
            rateLimitRemaining = rateLimitRemaining,
            rateLimitResetAt = rateLimitResetAt,
        )
    }

    override suspend fun setApiKey(providerId: String, apiKey: String) = withContext(ioDispatcher) {
        secureStorage.saveApiKey(providerId, apiKey)
    }

    override suspend fun getApiKey(providerId: String): String? = withContext(ioDispatcher) {
        secureStorage.getApiKey(providerId)
    }

    override suspend fun clearApiKey(providerId: String) = withContext(ioDispatcher) {
        secureStorage.deleteApiKey(providerId)
    }

    override suspend fun hasApiKey(providerId: String): Boolean = withContext(ioDispatcher) {
        secureStorage.hasApiKey(providerId)
    }

    override suspend fun testConnection(providerId: String): ProviderConnectionResult =
        withContext(ioDispatcher) {
            val provider = getById(providerId)
                ?: return@withContext ProviderConnectionResult(
                    providerId = providerId,
                    isConnected = false,
                    errorMessage = "Provider not found",
                    testedAt = System.currentTimeMillis(),
                )
            val result = aiRemoteDataSource.testConnection(provider)
            aiProviderDao.updateConnectionStatus(
                id = providerId,
                isConnected = result.isConnected,
                lastTestedAt = result.testedAt,
                errorMessage = result.errorMessage,
            )
            result
        }

    override suspend fun fetchAvailableModels(providerId: String): List<ModelConfig> =
        withContext(ioDispatcher) {
            val provider = getById(providerId) ?: return@withContext emptyList()
            aiRemoteDataSource.fetchAvailableModels(provider)
        }

    override fun streamChatCompletion(request: AiCompletionRequest): Flow<AiStreamChunk> =
        aiRemoteDataSource.streamChatCompletion(request)
            .flowOn(ioDispatcher)

    override suspend fun completeChat(request: AiCompletionRequest): AiCompletionResponse =
        withContext(ioDispatcher) {
            aiRemoteDataSource.completeChat(request)
        }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        secureStorage.clearAllKeys()
        aiProviderDao.deleteAll()
        seeded = false
    }

    private fun hasStoredKey(entity: AiProviderEntity, storedIds: Set<String>): Boolean =
        entity.id in storedIds || entity.type in storedIds

    private suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            if (aiProviderDao.getAllOnce().isEmpty()) {
                val defaultProviders = listOf(
                    ProviderType.OpenRouter,
                    ProviderType.Groq,
                    ProviderType.Gemini,
                    ProviderType.OpenAI,
                    ProviderType.Anthropic,
                    ProviderType.Mistral,
                    ProviderType.DeepSeek,
                    ProviderType.TogetherAI,
                    ProviderType.Cerebras,
                ).map { type ->
                    AiProviderEntity(
                        id = type.storageKey,
                        name = type.displayName,
                        type = type.storageKey,
                        baseUrl = type.defaultBaseUrl,
                        isActive = true,
                        isConnected = false,
                        supportsStreaming = true,
                        supportsToolCalls = type != ProviderType.Cerebras,
                        supportsVision = type in setOf(
                            ProviderType.OpenRouter,
                            ProviderType.Gemini,
                            ProviderType.OpenAI,
                            ProviderType.Anthropic,
                            ProviderType.Mistral,
                        ),
                    )
                }
                aiProviderDao.insertAll(defaultProviders)
            }
            seeded = true
        }
    }
}
