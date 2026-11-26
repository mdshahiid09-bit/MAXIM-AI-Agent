package com.maxim.jarvis.feature.providers

import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.ModelConfig
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderRoutingTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `vision task rejects model without vision support`() {
        val textOnlyModel = ModelConfig(
            id = "m1",
            providerId = "p1",
            modelId = "llama-3.3-70b",
            displayName = "Llama 3.3 70B",
            supportsVision = false,
            supportsToolCalls = true,
            supportsStreaming = true,
        )

        val result = ProviderRoutingPolicy.validateAssignment(TaskType.Vision, textOnlyModel)
        assertTrue(result is RoutingCompatibility.Incompatible)
    }

    @Test
    fun `vision task accepts model with vision support`() {
        val visionModel = ModelConfig(
            id = "m2",
            providerId = "p1",
            modelId = "gpt-4o",
            displayName = "GPT-4o",
            supportsVision = true,
            supportsToolCalls = true,
            supportsStreaming = true,
        )

        val result = ProviderRoutingPolicy.validateAssignment(TaskType.Vision, visionModel)
        assertEquals(RoutingCompatibility.Compatible, result)
    }

    @Test
    fun `agent task rejects model without tool calling`() {
        val noToolsModel = ModelConfig(
            id = "m3",
            providerId = "p1",
            modelId = "basic-chat",
            displayName = "Basic Chat",
            supportsToolCalls = false,
        )

        val result = ProviderRoutingPolicy.validateAssignment(TaskType.Agent, noToolsModel)
        assertTrue(result is RoutingCompatibility.Incompatible)
    }

    @Test
    fun `coding task warns when model lacks tool calling`() {
        val noToolsModel = ModelConfig(
            id = "m4",
            providerId = "p1",
            modelId = "coder-lite",
            displayName = "Coder Lite",
            supportsToolCalls = false,
        )

        val result = ProviderRoutingPolicy.validateAssignment(TaskType.Coding, noToolsModel)
        assertTrue(result is RoutingCompatibility.Warning)
    }

    @Test
    fun `fast task warns when streaming is disabled`() {
        val nonStreamingModel = ModelConfig(
            id = "m5",
            providerId = "p1",
            modelId = "batch-model",
            displayName = "Batch Model",
            supportsStreaming = false,
        )

        val result = ProviderRoutingPolicy.validateAssignment(TaskType.Fast, nonStreamingModel)
        assertTrue(result is RoutingCompatibility.Warning)
    }

    @Test
    fun `eligibleModelsForTask filters incompatible models`() {
        val visionModel = ModelConfig(
            id = "v1",
            providerId = "p1",
            modelId = "gemini-2.0-flash",
            displayName = "Gemini 2.0 Flash",
            supportsVision = true,
            supportsToolCalls = true,
        )
        val textModel = ModelConfig(
            id = "t1",
            providerId = "p2",
            modelId = "deepseek-r1",
            displayName = "DeepSeek R1",
            supportsVision = false,
            supportsToolCalls = false,
        )

        val eligibleForVision = ProviderRoutingPolicy.eligibleModelsForTask(
            taskType = TaskType.Vision,
            models = listOf(visionModel, textModel),
        )
        assertEquals(listOf(visionModel), eligibleForVision)

        val eligibleForAgent = ProviderRoutingPolicy.eligibleModelsForTask(
            taskType = TaskType.Agent,
            models = listOf(visionModel, textModel),
        )
        assertEquals(listOf(visionModel), eligibleForAgent)
    }

    @Test
    fun `viewModel seeds all 10 provider types and enforces routing capabilities`() = runTest {
        val providerRepo = mockk<AiProviderRepository>(relaxed = true)
        val modelRepo = mockk<ModelConfigRepository>(relaxed = true)

        val visionModel = ModelConfig(
            id = "m-vision",
            providerId = "provider_gemini",
            modelId = "gemini-2.0-flash",
            displayName = "Gemini 2.0 Flash",
            supportsVision = true,
            supportsToolCalls = true,
            supportsStreaming = true,
        )
        val textModel = ModelConfig(
            id = "m-text",
            providerId = "provider_groq",
            modelId = "llama-3.1-8b",
            displayName = "Llama 3.1 8B",
            supportsVision = false,
            supportsToolCalls = false,
            supportsStreaming = true,
        )

        coEvery { providerRepo.getAll() } returns emptyList()
        every { providerRepo.observeAll() } returns flowOf(
            listOf(
                AiProvider(id = "provider_gemini", name = "Google Gemini", type = ProviderType.Gemini),
                AiProvider(id = "provider_groq", name = "Groq", type = ProviderType.Groq),
            ),
        )
        every { modelRepo.observeAll() } returns flowOf(listOf(visionModel, textModel))

        val viewModel = ProvidersViewModel(providerRepo, modelRepo)

        coVerify(exactly = 1) {
            providerRepo.insertAll(match { list -> list.size == ProviderType.entries.size })
        }

        // Incompatible assignment should not update repository
        viewModel.assignModelToTask(TaskType.Vision, textModel)
        coVerify(exactly = 0) {
            modelRepo.update(match { it.id == textModel.id && it.taskType == TaskType.Vision })
        }
        assertTrue(viewModel.uiState.value.snackbarMessage?.contains("Vision") == true)

        // Compatible assignment should update repository
        viewModel.assignModelToTask(TaskType.Vision, visionModel)
        coVerify(exactly = 1) {
            modelRepo.update(match { it.id == visionModel.id && it.taskType == TaskType.Vision && it.isActive })
        }
    }
}
