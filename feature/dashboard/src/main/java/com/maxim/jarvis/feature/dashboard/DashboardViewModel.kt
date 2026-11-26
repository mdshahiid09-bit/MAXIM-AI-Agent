package com.maxim.jarvis.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.AiProvider
import com.maxim.jarvis.domain.model.AppSettings
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import com.maxim.jarvis.domain.repository.AiProviderRepository
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import com.maxim.jarvis.domain.usecase.CheckForUpdateUseCase
import com.maxim.jarvis.domain.usecase.SendMessageEvent
import com.maxim.jarvis.domain.usecase.SendMessageUseCase
import com.maxim.jarvis.domain.usecase.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Summary of configured AI provider connectivity for the dashboard status bar.
 */
data class ProviderStatusSummary(
    val totalProviders: Int = 0,
    val activeProviders: Int = 0,
    val connectedProviders: Int = 0,
    val primaryProviderName: String? = null,
)

/**
 * Aggregated domain data rendered by [DashboardScreen].
 */
data class DashboardContent(
    val greeting: String,
    val userName: String,
    val activePersona: Persona?,
    val recentConversations: List<Conversation>,
    val activeTasks: List<TaskResult>,
    val activeDownloads: List<Download>,
    val providerSummary: ProviderStatusSummary,
    val settings: AppSettings,
    val availableUpdate: UpdateInfo?,
    val isRefreshing: Boolean = false,
)

/**
 * Lifecycle state for the Dashboard screen.
 */
sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Success(val data: DashboardContent) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

/**
 * One-off navigation and feedback events emitted by [DashboardViewModel].
 */
sealed interface DashboardEvent {
    data class NavigateToChatDetail(val conversationId: String) : DashboardEvent
    data class ShowMessage(val message: String) : DashboardEvent
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val personaRepository: PersonaRepository,
    private val conversationRepository: ConversationRepository,
    private val automationRepository: AutomationRepository,
    private val downloadRepository: DownloadRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val settingsRepository: SettingsRepository,
    private val updateRepository: UpdateRepository,
    private val checkForUpdateUseCase: CheckForUpdateUseCase,
    private val sendMessageUseCase: SendMessageUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _commandInput = MutableStateFlow("")
    val commandInput: StateFlow<String> = _commandInput

    private val _isRefreshing = MutableStateFlow(false)
    private val _isSubmittingCommand = MutableStateFlow(false)
    val isSubmittingCommand: StateFlow<Boolean> = _isSubmittingCommand

    private val _events = MutableSharedFlow<DashboardEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DashboardEvent> = _events.asSharedFlow()

    private val coreStreamsFlow = combine(
        personaRepository.observeActive(),
        conversationRepository.observeActive(),
        automationRepository.observeRecentTasks(limit = MAX_RECENT_TASKS),
        downloadRepository.observeActive(),
        aiProviderRepository.observeAll(),
    ) { activePersona, conversations, tasks, downloads, providers ->
        CoreDashboardSnapshot(
            activePersona = activePersona,
            conversations = conversations,
            tasks = tasks,
            downloads = downloads,
            providers = providers,
        )
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        coreStreamsFlow,
        settingsRepository.observeSettings(),
        updateRepository.observeLatestStoredUpdate(),
        _isRefreshing,
    ) { snapshot, settings, latestUpdate, isRefreshing ->
        val activeTasks = snapshot.tasks.filter {
            it.status == TaskStatus.Running || it.status == TaskStatus.Pending
        }
        val availableUpdate = latestUpdate?.takeIf {
            it.status == UpdateStatus.Available || it.status == UpdateStatus.Downloaded
        }
        val providerSummary = buildProviderSummary(snapshot.providers)
        val userName = settings.userName.ifBlank { "User" }

        DashboardUiState.Success(
            DashboardContent(
                greeting = resolveGreeting(),
                userName = userName,
                activePersona = snapshot.activePersona,
                recentConversations = snapshot.conversations.take(MAX_RECENT_CONVERSATIONS),
                activeTasks = activeTasks,
                activeDownloads = snapshot.downloads,
                providerSummary = providerSummary,
                settings = settings,
                availableUpdate = availableUpdate,
                isRefreshing = isRefreshing,
            ),
        ) as DashboardUiState
    }
        .flowOn(ioDispatcher)
        .catch { throwable ->
            Timber.e(throwable, "Failed to observe dashboard state")
            emit(
                DashboardUiState.Error(
                    message = throwable.localizedMessage ?: "Unable to load dashboard state.",
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DashboardUiState.Loading,
        )

    init {
        refreshUpdatesIfEnabled()
    }

    fun onCommandInputChanged(value: String) {
        _commandInput.value = value
    }

    fun submitQuickCommand() {
        val prompt = _commandInput.value.trim()
        if (prompt.isEmpty() || _isSubmittingCommand.value) return

        viewModelScope.launch(ioDispatcher) {
            _isSubmittingCommand.value = true
            _commandInput.value = ""

            val conversationId = UUID.randomUUID().toString()
            val nowMs = DateTimeUtil.nowEpochMillis()
            val settings = settingsRepository.getSettings()
            val activePersona = personaRepository.getActive()

            val newConversation = Conversation(
                id = conversationId,
                title = prompt.take(60),
                createdAt = nowMs,
                updatedAt = nowMs,
                lastMessagePreview = prompt.take(140),
                personaId = activePersona?.id,
                providerId = settings.defaultProviderId,
                modelId = settings.defaultModelId,
                chatMode = settings.preferredChatMode,
            )

            try {
                conversationRepository.insert(newConversation)
                _events.emit(DashboardEvent.NavigateToChatDetail(conversationId))

                sendMessageUseCase(
                    conversationId = conversationId,
                    content = prompt,
                    chatMode = settings.preferredChatMode,
                    providerIdOverride = settings.defaultProviderId,
                    modelIdOverride = settings.defaultModelId,
                ).collect { event ->
                    if (event is SendMessageEvent.Failed) {
                        Timber.w("Quick command streaming failed: %s", event.errorMessage)
                    }
                }
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to submit quick command")
                _events.emit(
                    DashboardEvent.ShowMessage(
                        throwable.message ?: "Failed to start conversation.",
                    ),
                )
            } finally {
                _isSubmittingCommand.value = false
            }
        }
    }

    fun startNewChat(chatMode: ChatMode = ChatMode.General) {
        viewModelScope.launch(ioDispatcher) {
            val nowMs = DateTimeUtil.nowEpochMillis()
            val settings = settingsRepository.getSettings()
            val activePersona = personaRepository.getActive()
            val conversationId = UUID.randomUUID().toString()

            val conversation = Conversation(
                id = conversationId,
                title = "New Chat",
                createdAt = nowMs,
                updatedAt = nowMs,
                personaId = activePersona?.id,
                providerId = settings.defaultProviderId,
                modelId = settings.defaultModelId,
                chatMode = chatMode,
            )
            conversationRepository.insert(conversation)
            _events.emit(DashboardEvent.NavigateToChatDetail(conversationId))
        }
    }

    fun refresh() {
        if (_isRefreshing.value) return
        viewModelScope.launch(ioDispatcher) {
            _isRefreshing.value = true
            try {
                when (val result = checkForUpdateUseCase()) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _events.emit(
                            DashboardEvent.ShowMessage(
                                "Update ${result.updateInfo.version} is available",
                            ),
                        )
                    }
                    is UpdateCheckResult.Error -> {
                        Timber.w(result.throwable, "Dashboard update check error: %s", result.message)
                    }
                    is UpdateCheckResult.UpToDate -> Unit
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private fun refreshUpdatesIfEnabled() {
        viewModelScope.launch(ioDispatcher) {
            try {
                val settings = settingsRepository.getSettings()
                if (settings.autoCheckUpdates) {
                    checkForUpdateUseCase()
                }
            } catch (throwable: Throwable) {
                Timber.d(throwable, "Background update check skipped")
            }
        }
    }

    private fun buildProviderSummary(providers: List<AiProvider>): ProviderStatusSummary {
        val active = providers.filter { it.isActive }
        val connected = active.filter { it.isConnected || it.hasApiKey || !it.type.requiresApiKey }
        val primary = connected.firstOrNull()?.name ?: active.firstOrNull()?.name
        return ProviderStatusSummary(
            totalProviders = providers.size,
            activeProviders = active.size,
            connectedProviders = connected.size,
            primaryProviderName = primary,
        )
    }

    private fun resolveGreeting(): String {
        val hour = Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .hour
        return when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Good night"
        }
    }

    private data class CoreDashboardSnapshot(
        val activePersona: Persona?,
        val conversations: List<Conversation>,
        val tasks: List<TaskResult>,
        val downloads: List<Download>,
        val providers: List<AiProvider>,
    )

    companion object {
        private const val MAX_RECENT_CONVERSATIONS = 5
        private const val MAX_RECENT_TASKS = 10
    }
}
