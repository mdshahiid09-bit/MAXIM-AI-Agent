package com.maxim.jarvis.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Conversation
import com.maxim.jarvis.domain.repository.ConversationRepository
import com.maxim.jarvis.domain.repository.PersonaRepository
import com.maxim.jarvis.domain.repository.SettingsRepository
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
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Filter tabs on the conversation list screen.
 */
enum class ChatListTab(val label: String) {
    All("All"),
    Pinned("Pinned"),
    Archived("Archived"),
}

/**
 * UI state for [ChatListScreen].
 */
sealed interface ChatListUiState {
    data object Loading : ChatListUiState
    data class Success(
        val selectedTab: ChatListTab,
        val searchQuery: String,
        val conversations: List<Conversation>,
        val totalActiveCount: Int,
        val pinnedCount: Int,
        val archivedCount: Int,
    ) : ChatListUiState

    data class Error(val message: String) : ChatListUiState
}

/**
 * One-off events emitted by [ChatListViewModel].
 */
sealed interface ChatListEvent {
    data class NavigateToChatDetail(val conversationId: String) : ChatListEvent
    data class ShowUndoDeleteSnackbar(val conversation: Conversation) : ChatListEvent
    data class ShowMessage(val message: String) : ChatListEvent
}

@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val conversationRepository: ConversationRepository,
    private val personaRepository: PersonaRepository,
    private val settingsRepository: SettingsRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(ChatListTab.All)
    private val _searchQuery = MutableStateFlow("")
    private var lastDeletedConversation: Conversation? = null

    private val _events = MutableSharedFlow<ChatListEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ChatListEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ChatListUiState> = combine(
        conversationRepository.observeAll(),
        _selectedTab,
        _searchQuery,
    ) { allConversations, tab, query ->
        val activeList = allConversations.filter { !it.isArchived }
        val pinnedList = activeList.filter { it.isPinned }
        val archivedList = allConversations.filter { it.isArchived }

        val tabList = when (tab) {
            ChatListTab.All -> activeList.sortedWith(
                compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.updatedAt },
            )
            ChatListTab.Pinned -> pinnedList.sortedByDescending { it.updatedAt }
            ChatListTab.Archived -> archivedList.sortedByDescending { it.updatedAt }
        }

        val trimmedQuery = query.trim()
        val filtered = if (trimmedQuery.isEmpty()) {
            tabList
        } else {
            tabList.filter { convo ->
                convo.title.contains(trimmedQuery, ignoreCase = true) ||
                    (convo.lastMessagePreview?.contains(trimmedQuery, ignoreCase = true) == true)
            }
        }

        ChatListUiState.Success(
            selectedTab = tab,
            searchQuery = query,
            conversations = filtered,
            totalActiveCount = activeList.size,
            pinnedCount = pinnedList.size,
            archivedCount = archivedList.size,
        ) as ChatListUiState
    }
        .flowOn(ioDispatcher)
        .catch { throwable ->
            Timber.e(throwable, "Failed to observe conversations")
            emit(
                ChatListUiState.Error(
                    message = throwable.localizedMessage ?: "Failed to load conversations.",
                ),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ChatListUiState.Loading,
        )

    fun selectTab(tab: ChatListTab) {
        _selectedTab.value = tab
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun createNewConversation(chatMode: ChatMode? = null) {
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
                chatMode = chatMode ?: settings.preferredChatMode,
            )
            conversationRepository.insert(conversation)
            _events.emit(ChatListEvent.NavigateToChatDetail(conversationId))
        }
    }

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch(ioDispatcher) {
            val nowMs = DateTimeUtil.nowEpochMillis()
            conversationRepository.updatePinStatus(
                id = conversation.id,
                isPinned = !conversation.isPinned,
                updatedAt = nowMs,
            )
        }
    }

    fun toggleArchive(conversation: Conversation) {
        viewModelScope.launch(ioDispatcher) {
            val nowMs = DateTimeUtil.nowEpochMillis()
            conversationRepository.updateArchiveStatus(
                id = conversation.id,
                isArchived = !conversation.isArchived,
                updatedAt = nowMs,
            )
            val actionLabel = if (conversation.isArchived) "Unarchived" else "Archived"
            _events.emit(ChatListEvent.ShowMessage("$actionLabel \"${conversation.title}\""))
        }
    }

    fun renameConversation(conversation: Conversation, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch(ioDispatcher) {
            val updated = conversation.copy(
                title = cleaned,
                updatedAt = DateTimeUtil.nowEpochMillis(),
            )
            conversationRepository.update(updated)
        }
    }

    fun deleteConversation(conversation: Conversation) {
        viewModelScope.launch(ioDispatcher) {
            lastDeletedConversation = conversation
            conversationRepository.deleteById(conversation.id)
            _events.emit(ChatListEvent.ShowUndoDeleteSnackbar(conversation))
        }
    }

    fun undoDelete() {
        val deleted = lastDeletedConversation ?: return
        lastDeletedConversation = null
        viewModelScope.launch(ioDispatcher) {
            conversationRepository.insert(deleted)
        }
    }
}
