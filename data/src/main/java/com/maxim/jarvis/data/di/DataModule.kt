package com.maxim.jarvis.data.di

import com.maxim.jarvis.core.database.dao.AiProviderDao
import com.maxim.jarvis.core.network.AiProviderConfigResolver
import com.maxim.jarvis.core.network.interceptor.ApiKeyResolver
import com.maxim.jarvis.core.security.SecureStorage
import com.maxim.jarvis.data.datasource.local.SettingsDataStore
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toNetworkConfig
import com.maxim.jarvis.data.repository.AiProviderRepositoryImpl
import com.maxim.jarvis.data.repository.AutomationRepositoryImpl
import com.maxim.jarvis.data.repository.ConversationRepositoryImpl
import com.maxim.jarvis.data.repository.DownloadRepositoryImpl
import com.maxim.jarvis.data.repository.MemoryRepositoryImpl
import com.maxim.jarvis.data.repository.MessageRepositoryImpl
import com.maxim.jarvis.data.repository.ModelConfigRepositoryImpl
import com.maxim.jarvis.data.repository.PersonaRepositoryImpl
import com.maxim.jarvis.data.repository.SettingsRepositoryImpl
import com.maxim.jarvis.data.repository.UpdateRepositoryImpl
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.MemoryRepository
import com.maxim.jarvis.domain.repository.MessageRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.net.URI
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {

    @Binds
    @Singleton
    abstract fun bindConversationRepository(
        impl: ConversationRepositoryImpl,
    ): ConversationRepository

    @Binds
    @Singleton
    abstract fun bindMessageRepository(
        impl: MessageRepositoryImpl,
    ): MessageRepository

    @Binds
    @Singleton
    abstract fun bindPersonaRepository(
        impl: PersonaRepositoryImpl,
    ): PersonaRepository

    @Binds
    @Singleton
    abstract fun bindMemoryRepository(
        impl: MemoryRepositoryImpl,
    ): MemoryRepository

    @Binds
    @Singleton
    abstract fun bindAiProviderRepository(
        impl: AiProviderRepositoryImpl,
    ): AiProviderRepository

    @Binds
    @Singleton
    abstract fun bindModelConfigRepository(
        impl: ModelConfigRepositoryImpl,
    ): ModelConfigRepository

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(
        impl: DownloadRepositoryImpl,
    ): DownloadRepository

    @Binds
    @Singleton
    abstract fun bindAutomationRepository(
        impl: AutomationRepositoryImpl,
    ): AutomationRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: SettingsRepositoryImpl,
    ): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindUpdateRepository(
        impl: UpdateRepositoryImpl,
    ): UpdateRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideApiKeyResolver(
        secureStorage: SecureStorage,
        aiProviderDao: AiProviderDao,
    ): ApiKeyResolver = ApiKeyResolver { providerType, host ->
        if (providerType != null) {
            secureStorage.getApiKey(providerType.id)?.let { return@ApiKeyResolver it }
        }

        val providers = runBlocking(Dispatchers.IO) {
            aiProviderDao.getAllOnce()
        }
        val matchingProvider = providers.firstOrNull { entity ->
            val entityHost = runCatching { URI(entity.baseUrl).host }.getOrNull()
            entityHost != null && entityHost.equals(host, ignoreCase = true)
        } ?: providers.firstOrNull { entity ->
            providerType != null && entity.type.equals(providerType.id, ignoreCase = true)
        }

        matchingProvider?.let { entity ->
            secureStorage.getApiKey(entity.id) ?: secureStorage.getApiKey(entity.type)
        }
    }

    @Provides
    @Singleton
    fun provideAiProviderConfigResolver(
        settingsDataStore: SettingsDataStore,
        aiProviderDao: AiProviderDao,
        secureStorage: SecureStorage,
    ): AiProviderConfigResolver = AiProviderConfigResolver {
        val settings = settingsDataStore.getSettings()
        val storedIds = secureStorage.getStoredProviderIds()

        val preferredEntity = settings.defaultProviderId
            ?.takeIf { it.isNotBlank() }
            ?.let { aiProviderDao.getByIdOnce(it) }
            ?.takeIf { it.isActive }

        val resolvedEntity = preferredEntity ?: run {
            val activeProviders = aiProviderDao.getAllOnce().filter { it.isActive }
            activeProviders.firstOrNull { it.isConnected && (it.id in storedIds || it.type in storedIds) }
                ?: activeProviders.firstOrNull { it.id in storedIds || it.type in storedIds }
                ?: activeProviders.firstOrNull()
        } ?: return@AiProviderConfigResolver null

        val apiKey = secureStorage.getApiKey(resolvedEntity.id)
            ?: secureStorage.getApiKey(resolvedEntity.type)
            ?: ""

        resolvedEntity
            .toDomain(hasApiKey = apiKey.isNotBlank())
            .toNetworkConfig(
                apiKey = apiKey,
                defaultModel = settings.defaultModelId,
            )
    }
}
