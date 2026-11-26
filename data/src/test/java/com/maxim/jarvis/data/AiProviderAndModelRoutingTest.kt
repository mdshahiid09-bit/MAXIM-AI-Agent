package com.maxim.jarvis.data

import app.cash.turbine.test
import com.maxim.jarvis.core.database.dao.AiProviderDao
import com.maxim.jarvis.core.database.dao.ModelConfigDao
import com.maxim.jarvis.core.database.entity.AiProviderEntity
import com.maxim.jarvis.core.database.entity.ModelConfigEntity
import com.maxim.jarvis.core.network.AiApiService
import com.maxim.jarvis.core.network.model.ChatCompletionChunk
import com.maxim.jarvis.core.network.model.ChunkChoice
import com.maxim.jarvis.core.network.model.ChunkDelta
import com.maxim.jarvis.core.network.model.FunctionCall
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.core.network.model.TokenUsage
import com.maxim.jarvis.core.network.model.ToolCall
import com.maxim.jarvis.core.security.SecureStorage
import com.maxim.jarvis.data.datasource.remote.AiRemoteDataSource
import com.maxim.jarvis.data.repository.AiProviderRepositoryImpl
import com.maxim.jarvis.data.repository.ModelConfigRepositoryImpl
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiCompletionRequest
import com.maxim.jarvis.domain.repository.AiStreamChunk
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AiProviderAndModelRoutingTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var aiProviderDao: AiProviderDao
    private lateinit var modelConfigDao: ModelConfigDao
    private lateinit var secureStorage: SecureStorage
    private lateinit var aiApiService: AiApiService
    private lateinit var aiRemoteDataSource: AiRemoteDataSource
    private lateinit var aiProviderRepository: AiProviderRepositoryImpl
    private lateinit var modelConfigRepository: ModelConfigRepositoryImpl

    private val storedProviderIdsFlow = MutableStateFlow<Set<String>>(emptySet())

    @Before
    fun setUp() {
        aiProviderDao = mockk(relaxed = true)
        modelConfigDao = mockk(relaxed = true)
        secureStorage = mockk(relaxed = true)
        aiApiService = mockk(relaxed = true)

        every { secureStorage.storedProviderIds } returns storedProviderIdsFlow
        every { secureStorage.getStoredProviderIds() } answers { storedProviderIdsFlow.value }

        aiRemoteDataSource = AiRemoteDataSource(
            aiApiService = aiApiService,
            secureStorage = secureStorage,
        )
        aiProviderRepository = AiProviderRepositoryImpl(
            aiProviderDao = aiProviderDao,
            secureStorage = secureStorage,
            aiRemoteDataSource = aiRemoteDataSource,
            ioDispatcher = testDispatcher,
        )
        modelConfigRepository = ModelConfigRepositoryImpl(
            modelConfigDao = modelConfigDao,
            ioDispatcher = testDispatcher,
        )
    }

    @Test
    fun `getAll seeds default providers when database is empty`() = runTest {
        val insertedSlot = slot<List<AiProviderEntity>>()
        coEvery { aiProviderDao.getAllOnce() } returnsMany listOf(
            emptyList(),
            listOf(
                AiProviderEntity(
                    id = "openrouter",
                    name = "OpenRouter",
                    type = "openrouter",
                    baseUrl = "https://openrouter.ai/api/v1",
                ),
            ),
        )
        coEvery { aiProviderDao.insertAll(capture(insertedSlot)) } returns Unit

        val providers = aiProviderRepository.getAll()

        coVerify(exactly = 1) { aiProviderDao.insertAll(any()) }
        assertEquals(9, insertedSlot.captured.size)
        assertTrue(insertedSlot.captured.any { it.id == "openrouter" })
        assertTrue(insertedSlot.captured.any { it.id == "groq" })
        assertTrue(insertedSlot.captured.any { it.id == "gemini" })
        assertEquals(1, providers.size)
    }

    @Test
    fun `testConnection updates provider connection status in dao`() = runTest {
        val entity = AiProviderEntity(
            id = "groq",
            name = "Groq",
            type = "groq",
            baseUrl = "https://api.groq.com/openai/v1",
        )
        coEvery { aiProviderDao.getAllOnce() } returns listOf(entity)
        coEvery { aiProviderDao.getByIdOnce("groq") } returns entity
        every { secureStorage.getApiKey("groq") } returns "gsk_test_key"
        coEvery { aiApiService.testConnection(any()) } returns true
        coEvery { aiApiService.listModels(any()) } returns listOf(
            ModelInfo(id = "llama-3.3-70b-versatile", name = "Llama 3.3 70B"),
        )

        val result = aiProviderRepository.testConnection("groq")

        assertTrue(result.isConnected)
        assertEquals(1, result.availableModelsCount)
        coVerify {
            aiProviderDao.updateConnectionStatus(
                id = "groq",
                isConnected = true,
                lastTestedAt = result.testedAt,
                errorMessage = null,
            )
        }
    }

    @Test
    fun `streamChatCompletion emits started reasoning content tool call and completed`() = runTest {
        val provider = AiProvider(
            id = "openai",
            name = "OpenAI",
            type = ProviderType.OpenAI,
        )
        val model = ModelConfig(
            id = "openai_gpt-4o",
            providerId = "openai",
            modelId = "gpt-4o",
            displayName = "GPT-4o",
        )
        val request = AiCompletionRequest(
            provider = provider,
            model = model,
            systemPrompt = "You are MAXIM.",
            messages = listOf(
                Message(
                    conversationId = "c-1",
                    role = Role.User,
                    content = "Check weather",
                ),
            ),
        )

        every { secureStorage.getApiKey("openai") } returns "sk-test"
        every { aiApiService.sendChatCompletion(any(), any()) } returns flowOf(
            ChatCompletionChunk(
                model = "gpt-4o",
                choices = listOf(
                    ChunkChoice(delta = ChunkDelta(reasoningContent = "Thinking...")),
                ),
            ),
            ChatCompletionChunk(
                model = "gpt-4o",
                choices = listOf(
                    ChunkChoice(delta = ChunkDelta(content = "Hello ")),
                ),
            ),
            ChatCompletionChunk(
                model = "gpt-4o",
                choices = listOf(
                    ChunkChoice(
                        delta = ChunkDelta(
                            content = "world!",
                            toolCalls = listOf(
                                ToolCall(
                                    id = "call_1",
                                    index = 0,
                                    function = FunctionCall(
                                        name = "get_weather",
                                        arguments = """{"city":"NYC"}""",
                                    ),
                                ),
                            ),
                        ),
                        finishReason = "stop",
                    ),
                ),
                usage = TokenUsage(promptTokens = 10, completionTokens = 5, totalTokens = 15),
            ),
        )

        aiProviderRepository.streamChatCompletion(request).test {
            assertTrue(awaitItem() is AiStreamChunk.Started)
            assertEquals(AiStreamChunk.ReasoningDelta("Thinking..."), awaitItem())
            assertEquals(AiStreamChunk.ContentDelta("Hello "), awaitItem())
            assertEquals(AiStreamChunk.ContentDelta("world!"), awaitItem())
            val toolChunk = awaitItem() as AiStreamChunk.ToolCallReceived
            assertEquals("get_weather", toolChunk.toolCall.name)
            assertEquals("""{"city":"NYC"}""", toolChunk.toolCall.argumentsJson)
            val completed = awaitItem() as AiStreamChunk.Completed
            assertEquals("Hello world!", completed.fullContent)
            assertEquals("Thinking...", completed.reasoningContent)
            assertEquals(15, completed.totalTokens)
            awaitComplete()
        }
    }

    @Test
    fun `model routing falls back from specialized task to general and default`() = runTest {
        val generalEntity = ModelConfigEntity(
            id = "m-general",
            providerId = "openrouter",
            modelId = "anthropic/claude-3.5-sonnet",
            displayName = "Claude 3.5 Sonnet",
            taskType = ModelConfigEntity.TASK_GENERAL,
            isDefault = true,
        )
        coEvery { modelConfigDao.getPreferredForTaskType("coding") } returns null
        coEvery { modelConfigDao.getPreferredForTaskType("general") } returns generalEntity

        val resolved = modelConfigRepository.getForTask(TaskType.Coding)

        assertEquals("m-general", resolved?.id)
        assertEquals(TaskType.General, resolved?.taskType)
    }
}
