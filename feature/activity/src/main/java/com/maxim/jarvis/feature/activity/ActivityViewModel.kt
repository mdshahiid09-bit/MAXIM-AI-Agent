package com.maxim.jarvis.feature.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.Download
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.UpdateInfo
import com.maxim.jarvis.domain.model.UpdateStatus
import com.maxim.jarvis.domain.repository.AutomationRepository
import com.maxim.jarvis.domain.repository.DownloadRepository
import com.maxim.jarvis.domain.repository.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ActivityFilter(val label: String) {
    ALL("All"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    RUNNING("Running"),
}

sealed interface ActivityTimelineItem {
    val id: String
    val timestamp: Long
    val filterCategory: ActivityFilter

    data class AgentTaskItem(
        val task: TaskResult,
    ) : ActivityTimelineItem {
        override val id: String = "task_${task.taskId}"
        override val timestamp: Long = task.startedAt
        override val filterCategory: ActivityFilter = when (task.status) {
            TaskStatus.Completed -> ActivityFilter.COMPLETED
            TaskStatus.Failed, TaskStatus.Cancelled -> ActivityFilter.FAILED
            TaskStatus.Pending, TaskStatus.Running -> ActivityFilter.RUNNING
        }
    }

    data class DownloadItem(
        val download: Download,
    ) : ActivityTimelineItem {
        override val id: String = "download_${download.id}"
        override val timestamp: Long = download.completedAt ?: download.startedAt
        override val filterCategory: ActivityFilter = when (download.status) {
            DownloadStatus.Completed -> ActivityFilter.COMPLETED
            DownloadStatus.Failed, DownloadStatus.Cancelled -> ActivityFilter.FAILED
            DownloadStatus.Pending, DownloadStatus.Downloading, DownloadStatus.Paused -> ActivityFilter.RUNNING
        }
    }

    data class UpdateItem(
        val update: UpdateInfo,
    ) : ActivityTimelineItem {
        override val id: String = "update_${update.id}"
        override val timestamp: Long = update.installedAt ?: update.downloadedAt ?: update.publishedAt ?: 0L
        override val filterCategory: ActivityFilter = when (update.status) {
            UpdateStatus.Installed, UpdateStatus.Downloaded, UpdateStatus.UpToDate -> ActivityFilter.COMPLETED
            UpdateStatus.Failed -> ActivityFilter.FAILED
            UpdateStatus.Available, UpdateStatus.Downloading, UpdateStatus.Installing -> ActivityFilter.RUNNING
        }
    }
}

data class ActivityUiState(
    val selectedFilter: ActivityFilter = ActivityFilter.ALL,
    val searchQuery: String = "",
    val items: List<ActivityTimelineItem> = emptyList(),
    val expandedTaskIds: Set<String> = emptySet(),
    val showClearConfirmation: Boolean = false,
    val isLoading: Boolean = true,
    val statusMessage: String? = null,
)

@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val automationRepository: AutomationRepository,
    private val updateRepository: UpdateRepository,
    private val downloadRepository: DownloadRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(ActivityFilter.ALL)
    private val searchQuery = MutableStateFlow("")
    private val expandedTaskIds = MutableStateFlow<Set<String>>(emptySet())
    private val showClearConfirmation = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val timelineItemsFlow = combine(
        automationRepository.observeTaskHistory(),
        downloadRepository.observeAll(),
        updateRepository.observeUpdateHistory(),
    ) { tasks, downloads, updates ->
        val taskItems = tasks.map { ActivityTimelineItem.AgentTaskItem(it) }
        val downloadItems = downloads.map { ActivityTimelineItem.DownloadItem(it) }
        val updateItems = updates.map { ActivityTimelineItem.UpdateItem(it) }
        (taskItems + downloadItems + updateItems).sortedByDescending { it.timestamp }
    }

    private val controlsFlow = combine(
        selectedFilter,
        searchQuery,
        expandedTaskIds,
        showClearConfirmation,
        statusMessage,
    ) { filter, query, expanded, showClear, status ->
        ControlsSnapshot(filter, query, expanded, showClear, status)
    }

    val uiState: StateFlow<ActivityUiState> = combine(
        timelineItemsFlow,
        controlsFlow,
    ) { allItems, controls ->
        val query = controls.searchQuery.trim()
        val filtered = allItems.filter { item ->
            val matchesFilter = controls.filter == ActivityFilter.ALL || item.filterCategory == controls.filter
            val matchesQuery = query.isEmpty() || matchesSearch(item, query)
            matchesFilter && matchesQuery
        }
        ActivityUiState(
            selectedFilter = controls.filter,
            searchQuery = controls.searchQuery,
            items = filtered,
            expandedTaskIds = controls.expandedTaskIds,
            showClearConfirmation = controls.showClearConfirmation,
            isLoading = false,
            statusMessage = controls.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ActivityUiState(isLoading = true),
    )

    fun onFilterSelected(filter: ActivityFilter) {
        selectedFilter.value = filter
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun toggleTaskExpanded(taskId: String) {
        expandedTaskIds.update { current ->
            if (taskId in current) current - taskId else current + taskId
        }
    }

    fun requestClearHistory() {
        showClearConfirmation.value = true
    }

    fun dismissClearHistory() {
        showClearConfirmation.value = false
    }

    fun confirmClearHistory() {
        showClearConfirmation.value = false
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                automationRepository.clearTaskHistory()
                updateRepository.clearHistory()
                downloadRepository.clearFinished()
            }.onSuccess {
                statusMessage.value = "Activity history cleared"
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Failed to clear activity history"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private fun matchesSearch(item: ActivityTimelineItem, query: String): Boolean = when (item) {
        is ActivityTimelineItem.AgentTaskItem -> {
            val task = item.task
            task.taskDescription.contains(query, ignoreCase = true) ||
                task.agentType.displayName.contains(query, ignoreCase = true) ||
                task.summary.orEmpty().contains(query, ignoreCase = true) ||
                task.error.orEmpty().contains(query, ignoreCase = true) ||
                task.steps.any {
                    it.title.contains(query, ignoreCase = true) ||
                        it.toolName.orEmpty().contains(query, ignoreCase = true)
                }
        }
        is ActivityTimelineItem.DownloadItem -> {
            item.download.fileName.contains(query, ignoreCase = true) ||
                item.download.errorMessage.orEmpty().contains(query, ignoreCase = true)
        }
        is ActivityTimelineItem.UpdateItem -> {
            item.update.releaseName.contains(query, ignoreCase = true) ||
                item.update.version.contains(query, ignoreCase = true)
        }
    }

    private data class ControlsSnapshot(
        val filter: ActivityFilter,
        val searchQuery: String,
        val expandedTaskIds: Set<String>,
        val showClearConfirmation: Boolean,
        val statusMessage: String?,
    )
}
