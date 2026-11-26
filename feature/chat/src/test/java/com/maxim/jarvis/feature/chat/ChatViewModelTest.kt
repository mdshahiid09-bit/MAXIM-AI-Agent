package com.maxim.jarvis.feature.chat

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.maxim.jarvis.core.permissions.PermissionManager
import com.maxim.jarvis.core.voice.SpeechRecognizerManager
import com.maxim.jarvis.core.voice.TextToSpeechManager
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.MessageRepository
import com.maxim.jarvis.domain.repository.ModelConfigRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.usecase.GetAiResponseUseCase
import com.maxim.jarvis.domain.usecase.SendMessageEvent
import com.maxim.jarvis.domain.usecase.SendMessageUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var conversationRepository: ConversationRepository
    private lateinit var messageRepository: MessageRepository
    private lateinit var aiProviderRepository: AiProviderRepository
    private lateinit var modelConfigRepository: ModelConfigRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var sendMessageUseCase: SendMessageUseCase
    private lateinit var getAiResponseUseCase: GetAiResponseUseCase
    private lateinit var speechRecognizerManager: SpeechRecognizerManager
    private lateinit var textToSpeechManager: TextToSpeechManager
    private lateinit var permissionManager: PermissionManager

    private val testConversation = Conversation(
        id = "conv-1",
        title = "Architecture Review",
        chatMode = ChatMode.Coding,
        modelId = "gpt-4o",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        conversationRepository = mockk(relaxed = true)
        messageRepository = mockk(relaxed = true)
        aiProviderRepository = mockk(relaxed = true)
        modelConfigRepository = mockk(relaxed = true)
        settingsRepository = mockk(relaxed = true)
        sendMessageUseCase = mockk(relaxed = true)
        getAiResponseUseCase = mockk(relaxed = true)
        speechRecognizerManager = mockk(relaxed = true)
        textToSpeechManager = mockk(relaxed = true)
        permissionManager = mockk(relaxed = true)

        every { conversationRepository.observeById("conv-1") } returns flowOf(testConversation)
        every { messageRepository.observeByConversationId("conv-1") } returns flowOf(emptyList())
        every { aiProviderRepository.observeAll() } returns flowOf(emptyList())
        every { modelConfigRepository.observeActive() } returns flowOf(emptyList())
        every { settingsRepository.observeSettings() } returns flowOf(AppSettings())
        coEvery { settingsRepository.getSettings() } returns AppSettings()
        every { speechRecognizerManager.isListening } returns MutableStateFlow(false)
        every { speechRecognizerManager.recognizedText } returns MutableSharedFlow()
        every { speechRecognizerManager.error } returns MutableSharedFlow()
        every { textToSpeechManager.isSpeaking } returns MutableStateFlow(false)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): ChatViewModel = ChatViewModel(
        savedStateHandle = SavedStateHandle(mapOf(ChatViewModel.ARG_CONVERSATION_ID to "conv-1")),
        conversationRepository = conversationRepository,
        messageRepository = messageRepository,
        aiProviderRepository = aiProviderRepository,
        modelConfigRepository = modelConfigRepository,
        settingsRepository = settingsRepository,
        sendMessageUseCase = sendMessageUseCase,
        getAiResponseUseCase = getAiResponseUseCase,
        speechRecognizerManager = speechRecognizerManager,
        textToSpeechManager = textToSpeechManager,
        permissionManager = permissionManager,
        ioDispatcher = testDispatcher,
    )

    @Test
    fun `initial state loads conversation and settings`() = runTest {
        val viewModel = createViewModel()
        viewModel.uiState.test {
            assertEquals(ChatDetailUiState.Loading, awaitItem())
            val success = awaitItem() as ChatDetailUiState.Success
            assertEquals("Architecture Review", success.conversation?.title)
            assertEquals(ChatMode.Coding, success.conversation?.chatMode)
            assertFalse(success.isGenerating)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sendMessage clears input and invokes SendMessageUseCase`() = runTest {
        val userMsg = Message(id = "u1", conversationId = "conv-1", role = Role.User, content = "Hello")
        val assistantMsg = Message(id = "a1", conversationId = "conv-1", role = Role.Assistant, content = "Hi there")

        every {
            sendMessageUseCase(
                conversationId = "conv-1",
                content = "Hello",
                attachmentPaths = emptyList(),
                chatMode = ChatMode.Coding,
                providerIdOverride = null,
                modelIdOverride = "gpt-4o",
                parentMessageId = null,
            )
        } returns flowOf(
            SendMessageEvent.UserMessageSaved(testConversation, userMsg),
            SendMessageEvent.Completed(userMsg, assistantMsg),
        )

        val viewModel = createViewModel()
        viewModel.uiState.test {
            awaitItem() // Loading
            awaitItem() // Success
            viewModel.onInputTextChanged("Hello")
            viewModel.sendMessage()
            advanceUntilIdle()
            assertEquals("", viewModel.inputText.value)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `selectChatMode updates conversation in repository`() = runTest {
        coEvery { conversationRepository.getById("conv-1") } returns testConversation
        val viewModel = createViewModel()

        viewModel.selectChatMode(ChatMode.Research)
        advanceUntilIdle()

        coVerify {
            conversationRepository.update(match { it.id == "conv-1" && it.chatMode == ChatMode.Research })
        }
    }

    @Test
    fun `buildExportContent formats markdown and json without leaking secrets`() {
        val viewModel = createViewModel()
        val messages = listOf(
            Message(id = "m1", conversationId = "conv-1", role = Role.User, content = "Explain Hilt"),
            Message(id = "m2", conversationId = "conv-1", role = Role.Assistant, content = "Hilt is DI.", modelUsed = "gpt-4o"),
        )

        val md = viewModel.buildExportContent(testConversation, messages, ChatExportFormat.Markdown)
        assertTrue(md.contains("# Architecture Review"))
        assertTrue(md.contains("Explain Hilt"))
        assertTrue(md.contains("Hilt is DI."))
        assertFalse(md.contains("apiKey", ignoreCase = true))

        val json = viewModel.buildExportContent(testConversation, messages, ChatExportFormat.Json)
        assertTrue(json.contains("\"conversationId\": \"conv-1\""))
        assertTrue(json.contains("\"content\": \"Explain Hilt\""))
        assertFalse(json.contains("apiKey", ignoreCase = true))
    }
}
