package com.maxim.jarvis.feature.research

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.integrations.SourceVerificationStatus
import com.maxim.jarvis.core.integrations.WebResearchClient
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.Message
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.repository.AiStreamChunk
import com.maxim.jarvis.domain.usecase.GetAiResponseUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class ResearchMode(val label: String, val description: String) {
    QUICK("Quick", "Wikipedia + DuckDuckGo instant results"),
    DEEP("Deep", "Search + full-page extraction of top sources"),
    MULTI_SOURCE("Multi-Source", "Parallel cross-reference across multiple fetched pages"),
}

data class ResearchSourceCard(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val providerName: String,
    val snippet: String,
    val extractedContent: String? = null,
    val status: SourceVerificationStatus,
    val error: String? = null,
)

data class ResearchHistoryEntry(
    val query: String,
    val mode: ResearchMode,
    val timestamp: Long = DateTimeUtil.nowEpochMillis(),
)

data class ResearchUiState(
    val query: String = "",
    val selectedMode: ResearchMode = ResearchMode.QUICK,
    val isSearching: Boolean = false,
    val isSynthesizing: Boolean = false,
    val activeQuery: String? = null,
    val verifiedSources: List<ResearchSourceCard> = emptyList(),
    val fetchedSources: List<ResearchSourceCard> = emptyList(),
    val unavailableSources: List<ResearchSourceCard> = emptyList(),
    val synthesizedReport: String = "",
    val errorMessage: String? = null,
    val searchHistory: List<ResearchHistoryEntry> = emptyList(),
)

@HiltViewModel
class ResearchViewModel @Inject constructor(
    private val webResearchClient: WebResearchClient,
    private val getAiResponseUseCase: GetAiResponseUseCase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ResearchUiState())
    val uiState: StateFlow<ResearchUiState> = _uiState.asStateFlow()

    private var researchJob: Job? = null

    fun onQueryChanged(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun onModeSelected(mode: ResearchMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun runHistoryQuery(entry: ResearchHistoryEntry) {
        _uiState.update { it.copy(query = entry.query, selectedMode = entry.mode) }
        startResearch()
    }

    fun startResearch() {
        val trimmedQuery = _uiState.value.query.trim()
        if (trimmedQuery.isEmpty()) return

        val mode = _uiState.value.selectedMode
        researchJob?.cancel()

        _uiState.update { state ->
            val updatedHistory = (listOf(ResearchHistoryEntry(trimmedQuery, mode)) +
                state.searchHistory.filterNot { it.query.equals(trimmedQuery, ignoreCase = true) }).take(15)
            state.copy(
                isSearching = true,
                isSynthesizing = false,
                activeQuery = trimmedQuery,
                verifiedSources = emptyList(),
                fetchedSources = emptyList(),
                unavailableSources = emptyList(),
                synthesizedReport = "",
                errorMessage = null,
                searchHistory = updatedHistory,
            )
        }

        researchJob = viewModelScope.launch(ioDispatcher) {
            try {
                val (wikiResult, ddgResult) = coroutineScope {
                    val wikiDeferred = async { webResearchClient.searchWikipedia(trimmedQuery, limit = 5) }
                    val ddgDeferred = async { webResearchClient.searchDuckDuckGo(trimmedQuery, limit = 6) }
                    wikiDeferred.await() to ddgDeferred.await()
                }

                val verifiedList = mutableListOf<ResearchSourceCard>()
                val fetchedList = mutableListOf<ResearchSourceCard>()
                val unavailableList = mutableListOf<ResearchSourceCard>()

                if (wikiResult.items.isNotEmpty()) {
                    wikiResult.items.forEach { item ->
                        verifiedList += ResearchSourceCard(
                            title = item.title,
                            url = item.url,
                            providerName = wikiResult.sourceName,
                            snippet = item.snippet,
                            status = SourceVerificationStatus.VERIFIED,
                        )
                    }
                } else {
                    unavailableList += ResearchSourceCard(
                        title = "Wikipedia Search",
                        url = "https://en.wikipedia.org",
                        providerName = wikiResult.sourceName,
                        snippet = "",
                        status = SourceVerificationStatus.UNAVAILABLE,
                        error = wikiResult.error ?: "No matching Wikipedia articles found.",
                    )
                }

                if (ddgResult.items.isNotEmpty()) {
                    ddgResult.items.forEach { item ->
                        fetchedList += ResearchSourceCard(
                            title = item.title,
                            url = item.url,
                            providerName = ddgResult.sourceName,
                            snippet = item.snippet,
                            status = SourceVerificationStatus.FETCHED,
                        )
                    }
                } else {
                    unavailableList += ResearchSourceCard(
                        title = "DuckDuckGo Instant Answer",
                        url = "https://duckduckgo.com",
                        providerName = ddgResult.sourceName,
                        snippet = "",
                        status = SourceVerificationStatus.UNAVAILABLE,
                        error = ddgResult.error ?: "No instant-answer results returned.",
                    )
                }

                val pagesToFetchCount = when (mode) {
                    ResearchMode.QUICK -> 0
                    ResearchMode.DEEP -> 2
                    ResearchMode.MULTI_SOURCE -> 4
                }

                if (pagesToFetchCount > 0) {
                    val candidateUrls = (verifiedList + fetchedList)
                        .map { it.url }
                        .distinct()
                        .take(pagesToFetchCount)

                    val pageResults = coroutineScope {
                        candidateUrls.map { url -> async { webResearchClient.fetchWebPage(url) } }.awaitAll()
                    }

                    pageResults.forEach { page ->
                        if (page.status == SourceVerificationStatus.UNAVAILABLE) {
                            unavailableList += ResearchSourceCard(
                                title = page.title.ifBlank { page.url },
                                url = page.url,
                                providerName = "Web Page",
                                snippet = "",
                                status = SourceVerificationStatus.UNAVAILABLE,
                                error = page.error ?: "Page unavailable",
                            )
                        } else {
                            val excerpt = page.readableText.take(2500)
                            val existingVerifiedIdx = verifiedList.indexOfFirst { it.url == page.url }
                            if (existingVerifiedIdx >= 0) {
                                verifiedList[existingVerifiedIdx] = verifiedList[existingVerifiedIdx].copy(
                                    extractedContent = excerpt,
                                )
                            } else {
                                val existingFetchedIdx = fetchedList.indexOfFirst { it.url == page.url }
                                if (existingFetchedIdx >= 0) {
                                    fetchedList[existingFetchedIdx] = fetchedList[existingFetchedIdx].copy(
                                        extractedContent = excerpt,
                                    )
                                } else {
                                    fetchedList += ResearchSourceCard(
                                        title = page.title.ifBlank { page.url },
                                        url = page.url,
                                        providerName = "Web Page",
                                        snippet = excerpt.take(240),
                                        extractedContent = excerpt,
                                        status = page.status,
                                    )
                                }
                            }
                        }
                    }
                }

                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isSynthesizing = true,
                        verifiedSources = verifiedList,
                        fetchedSources = fetchedList,
                        unavailableSources = unavailableList,
                    )
                }

                if (verifiedList.isEmpty() && fetchedList.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isSynthesizing = false,
                            synthesizedReport = "No live sources were retrieved for \"$trimmedQuery\". " +
                                "Check your network connection or try a broader search query.",
                        )
                    }
                    return@launch
                }

                synthesizeReport(
                    query = trimmedQuery,
                    mode = mode,
                    verified = verifiedList,
                    fetched = fetchedList,
                    unavailable = unavailableList,
                )
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isSearching = false, isSynthesizing = false) }
                throw cancelled
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        isSynthesizing = false,
                        errorMessage = t.message ?: "Research failed",
                    )
                }
            }
        }
    }

    private suspend fun synthesizeReport(
        query: String,
        mode: ResearchMode,
        verified: List<ResearchSourceCard>,
        fetched: List<ResearchSourceCard>,
        unavailable: List<ResearchSourceCard>,
    ) {
        val synthesisPrompt = buildString {
            appendLine("Research Query: $query")
            appendLine("Mode: ${mode.label}")
            appendLine()
            appendLine("=== VERIFIED SOURCES (Wikipedia API) ===")
            if (verified.isEmpty()) {
                appendLine("(None)")
            } else {
                verified.forEachIndexed { idx, src ->
                    appendLine("[V${idx + 1}] ${src.title} (${src.url})")
                    appendLine("Snippet: ${src.snippet}")
                    src.extractedContent?.let { appendLine("Excerpt: ${it.take(1200)}") }
                    appendLine()
                }
            }
            appendLine("=== LIVE FETCHED SOURCES ===")
            if (fetched.isEmpty()) {
                appendLine("(None)")
            } else {
                fetched.forEachIndexed { idx, src ->
                    appendLine("[F${idx + 1}] ${src.title} (${src.url})")
                    appendLine("Snippet: ${src.snippet}")
                    src.extractedContent?.let { appendLine("Excerpt: ${it.take(1200)}") }
                    appendLine()
                }
            }
            if (unavailable.isNotEmpty()) {
                appendLine("=== UNAVAILABLE SOURCES ===")
                unavailable.forEach { src ->
                    appendLine("- ${src.title} (${src.url}): ${src.error ?: "Unavailable"}")
                }
            }
        }

        val messages = listOf(
            Message(
                conversationId = "research-workspace",
                role = Role.User,
                content = synthesisPrompt,
            ),
        )

        val builder = StringBuilder()
        getAiResponseUseCase(
            messages = messages,
            systemPrompt = RESEARCH_SYSTEM_PROMPT,
            chatMode = ChatMode.Research,
            taskTypeOverride = TaskType.Research,
        ).collect { chunk ->
            when (chunk) {
                is AiStreamChunk.Started -> Unit
                is AiStreamChunk.ContentDelta -> {
                    builder.append(chunk.text)
                    _uiState.update { it.copy(synthesizedReport = builder.toString()) }
                }
                is AiStreamChunk.ReasoningDelta -> Unit
                is AiStreamChunk.ToolCallReceived -> Unit
                is AiStreamChunk.Completed -> {
                    _uiState.update {
                        it.copy(
                            synthesizedReport = chunk.fullContent.ifBlank { builder.toString() },
                            isSynthesizing = false,
                        )
                    }
                }
                is AiStreamChunk.Error -> {
                    val partial = builder.toString()
                    _uiState.update {
                        it.copy(
                            synthesizedReport = if (partial.isNotBlank()) partial else "",
                            errorMessage = chunk.message,
                            isSynthesizing = false,
                        )
                    }
                }
            }
        }
    }

    fun cancelResearch() {
        researchJob?.cancel()
        _uiState.update { it.copy(isSearching = false, isSynthesizing = false) }
    }

    fun buildShareableReport(): String {
        val state = _uiState.value
        return buildString {
            appendLine("# Research Report: ${state.activeQuery ?: state.query}")
            appendLine()
            appendLine("## Synthesized Summary")
            appendLine(state.synthesizedReport.ifBlank { "(No synthesized summary available)" })
            appendLine()
            appendLine("## Verified Sources")
            if (state.verifiedSources.isEmpty()) {
                appendLine("- None")
            } else {
                state.verifiedSources.forEach { appendLine("- ${it.title}: ${it.url}") }
            }
            appendLine()
            appendLine("## Live Fetched Sources")
            if (state.fetchedSources.isEmpty()) {
                appendLine("- None")
            } else {
                state.fetchedSources.forEach { appendLine("- ${it.title}: ${it.url}") }
            }
            if (state.unavailableSources.isNotEmpty()) {
                appendLine()
                appendLine("## Unavailable Sources")
                state.unavailableSources.forEach { appendLine("- ${it.title} (${it.url}): ${it.error}") }
            }
        }
    }

    companion object {
        private const val RESEARCH_SYSTEM_PROMPT =
            "You are MAXIM Research Analyst. Synthesize a concise, well-structured research report strictly " +
                "from the provided VERIFIED SOURCES and LIVE FETCHED SOURCES. Cite sources inline using [V1], [F1], etc. " +
                "Clearly separate confirmed facts from gaps or unavailable sources. Never invent URLs or facts."
    }
}
