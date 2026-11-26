package com.maxim.jarvis.core.network

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.network.model.AiApiException
import com.maxim.jarvis.core.network.model.AiProviderConfig
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChatCompletionRequest
import com.maxim.jarvis.core.network.model.ChatCompletionResponse
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.provider.ProviderFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default [AiApiService] implementation routing calls through [ProviderFactory] to the
 * appropriate provider client on the I/O dispatcher.
 */
@Singleton
class AiApiServiceImpl @Inject constructor(
    private val providerFactory: ProviderFactory,
    private val providerConfigResolver: Optional<AiProviderConfigResolver>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AiApiService {

    constructor(
        providerFactory: ProviderFactory,
        providerConfigResolver: AiProviderConfigResolver? = null,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        providerFactory = providerFactory,
        providerConfigResolver = Optional.ofNullable(providerConfigResolver),
        ioDispatcher = ioDispatcher,
    )

    override fun sendChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk> = flow {
        val provider = resolveActiveProviderOrThrow()
        emitAll(sendChatCompletion(request, provider))
    }.flowOn(ioDispatcher)

    override fun sendChatCompletion(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): Flow<ChatCompletionChunk> {
        val client = providerFactory.create(provider)
        return client.streamChatCompletion(request, provider).flowOn(ioDispatcher)
    }

    override suspend fun sendChatCompletionSync(
        request: ChatCompletionRequest,
    ): ChatCompletionResponse = withContext(ioDispatcher) {
        val provider = resolveActiveProviderOrThrow()
        sendChatCompletionSync(request, provider)
    }

    override suspend fun sendChatCompletionSync(
        request: ChatCompletionRequest,
        provider: AiProviderConfig,
    ): ChatCompletionResponse = withContext(ioDispatcher) {
        val client = providerFactory.create(provider)
        client.sendChatCompletionSync(request, provider)
    }

    override suspend fun listModels(provider: AiProviderConfig): List<ModelInfo> =
        withContext(ioDispatcher) {
            val client = providerFactory.create(provider)
            client.listModels(provider)
        }

    override suspend fun testConnection(provider: AiProviderConfig): Boolean =
        withContext(ioDispatcher) {
            val client = providerFactory.create(provider)
            client.testConnection(provider)
        }

    private suspend fun resolveActiveProviderOrThrow(): AiProviderConfig {
        val resolver = providerConfigResolver.orElse(null)
        return resolver?.resolveActiveProvider() ?: throw AiApiException(
            statusCode = 400,
            message = "No active AI provider configured. Pass an explicit AiProviderConfig or bind AiProviderConfigResolver.",
        )
    }
}
