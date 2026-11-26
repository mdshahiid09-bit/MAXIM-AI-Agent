package com.maxim.jarvis.core.integrations

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.isValidHttpUrl
import com.maxim.jarvis.core.common.normalizeWhitespace
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URI
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provenance classification for web research outputs.
 */
enum class SourceVerificationStatus {
    /** Returned from an authoritative structured API (e.g. Wikipedia API). */
    VERIFIED,

    /** Retrieved directly from a live web page or search endpoint. */
    FETCHED,

    /** Request failed, timed out, or URL was invalid. */
    UNAVAILABLE,
}

data class WebLink(
    val title: String,
    val url: String,
)

data class WebPageResult(
    val url: String,
    val title: String,
    val readableText: String,
    val links: List<WebLink>,
    val status: SourceVerificationStatus,
    val fetchedAt: Long = DateTimeUtil.nowEpochMillis(),
    val error: String? = null,
)

@Serializable
data class WebSearchItem(
    val title: String,
    val url: String,
    val snippet: String,
    val status: SourceVerificationStatus = SourceVerificationStatus.FETCHED,
)

data class WebSearchResult(
    val query: String,
    val items: List<WebSearchItem>,
    val status: SourceVerificationStatus,
    val sourceName: String,
    val error: String? = null,
)

/**
 * Fetches live web pages, parses clean readable text and links, and queries
 * Wikipedia REST/Action APIs and DuckDuckGo search endpoints via [OkHttpClient].
 */
@Singleton
class WebResearchClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /**
     * Downloads [url] and extracts clean readable text, title, and outbound links.
     */
    suspend fun fetchWebPage(url: String): WebPageResult = withContext(ioDispatcher) {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.isValidHttpUrl()) {
            return@withContext WebPageResult(
                url = trimmedUrl,
                title = "",
                readableText = "",
                links = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                error = "Invalid HTTP/HTTPS URL",
            )
        }

        val request = Request.Builder()
            .url(trimmedUrl)
            .header("User-Agent", "${Constants.USER_AGENT_PREFIX}/1.0")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext WebPageResult(
                        url = trimmedUrl,
                        title = "",
                        readableText = "",
                        links = emptyList(),
                        status = SourceVerificationStatus.UNAVAILABLE,
                        error = "HTTP ${response.code}",
                    )
                }

                val body = response.body?.string().orEmpty().take(MAX_HTML_CHARS)
                val title = HtmlParser.extractTitle(body)
                val readableText = HtmlParser.extractReadableText(body)
                val links = HtmlParser.extractLinks(body, baseUrl = trimmedUrl)

                WebPageResult(
                    url = trimmedUrl,
                    title = title,
                    readableText = readableText,
                    links = links,
                    status = SourceVerificationStatus.FETCHED,
                )
            }
        } catch (t: Throwable) {
            Timber.w(t, "Failed to fetch webpage %s", trimmedUrl)
            WebPageResult(
                url = trimmedUrl,
                title = "",
                readableText = "",
                links = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                error = t.message ?: "Network error",
            )
        }
    }

    /**
     * Searches Wikipedia using its public JSON API and marks returned results as [SourceVerificationStatus.VERIFIED].
     */
    suspend fun searchWikipedia(query: String, limit: Int = 5): WebSearchResult = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext WebSearchResult(
                query = trimmed,
                items = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                sourceName = "Wikipedia",
                error = "Query must not be blank",
            )
        }

        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val safeLimit = limit.coerceIn(1, 20)
        val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&utf8=1&srlimit=$safeLimit"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "${Constants.USER_AGENT_PREFIX}/1.0")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext WebSearchResult(
                        query = trimmed,
                        items = emptyList(),
                        status = SourceVerificationStatus.UNAVAILABLE,
                        sourceName = "Wikipedia",
                        error = "HTTP ${response.code}",
                    )
                }
                val raw = response.body?.string().orEmpty()
                val items = parseWikipediaSearchJson(raw)
                WebSearchResult(
                    query = trimmed,
                    items = items,
                    status = if (items.isNotEmpty()) SourceVerificationStatus.VERIFIED else SourceVerificationStatus.UNAVAILABLE,
                    sourceName = "Wikipedia",
                )
            }
        } catch (t: Throwable) {
            Timber.w(t, "Wikipedia search failed for %s", trimmed)
            WebSearchResult(
                query = trimmed,
                items = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                sourceName = "Wikipedia",
                error = t.message ?: "Network error",
            )
        }
    }

    /**
     * Queries DuckDuckGo Instant Answer JSON API and marks returned results as [SourceVerificationStatus.FETCHED].
     */
    suspend fun searchDuckDuckGo(query: String, limit: Int = 8): WebSearchResult = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext WebSearchResult(
                query = trimmed,
                items = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                sourceName = "DuckDuckGo",
                error = "Query must not be blank",
            )
        }

        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "${Constants.USER_AGENT_PREFIX}/1.0")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext WebSearchResult(
                        query = trimmed,
                        items = emptyList(),
                        status = SourceVerificationStatus.UNAVAILABLE,
                        sourceName = "DuckDuckGo",
                        error = "HTTP ${response.code}",
                    )
                }
                val raw = response.body?.string().orEmpty()
                val items = parseDuckDuckGoJson(raw, limit.coerceIn(1, 20))
                WebSearchResult(
                    query = trimmed,
                    items = items,
                    status = if (items.isNotEmpty()) SourceVerificationStatus.FETCHED else SourceVerificationStatus.UNAVAILABLE,
                    sourceName = "DuckDuckGo",
                )
            }
        } catch (t: Throwable) {
            Timber.w(t, "DuckDuckGo search failed for %s", trimmed)
            WebSearchResult(
                query = trimmed,
                items = emptyList(),
                status = SourceVerificationStatus.UNAVAILABLE,
                sourceName = "DuckDuckGo",
                error = t.message ?: "Network error",
            )
        }
    }

    internal fun parseWikipediaSearchJson(rawJson: String): List<WebSearchItem> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val searchArray = root["query"]?.jsonObject?.get("search")?.jsonArray ?: return emptyList()
        return searchArray.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val snippetHtml = obj["snippet"]?.jsonPrimitive?.content.orEmpty()
            val encodedTitle = URLEncoder.encode(title.replace(" ", "_"), Charsets.UTF_8.name())
            WebSearchItem(
                title = title,
                url = "https://en.wikipedia.org/wiki/$encodedTitle",
                snippet = HtmlParser.extractReadableText(snippetHtml),
                status = SourceVerificationStatus.VERIFIED,
            )
        }
    }

    internal fun parseDuckDuckGoJson(rawJson: String, limit: Int): List<WebSearchItem> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val items = mutableListOf<WebSearchItem>()

        val abstractText = root["AbstractText"]?.jsonPrimitive?.content.orEmpty()
        val abstractUrl = root["AbstractURL"]?.jsonPrimitive?.content.orEmpty()
        val heading = root["Heading"]?.jsonPrimitive?.content.orEmpty()
        if (abstractText.isNotBlank() && abstractUrl.isValidHttpUrl()) {
            items += WebSearchItem(
                title = heading.ifBlank { "Summary" },
                url = abstractUrl,
                snippet = abstractText.normalizeWhitespace(),
                status = SourceVerificationStatus.FETCHED,
            )
        }

        val relatedTopics = root["RelatedTopics"]?.jsonArray.orEmpty()
        for (entry in relatedTopics) {
            if (items.size >= limit) break
            val obj = entry as? JsonObject ?: continue
            val text = obj["Text"]?.jsonPrimitive?.content
            val firstUrl = obj["FirstURL"]?.jsonPrimitive?.content
            if (!text.isNullOrBlank() && !firstUrl.isNullOrBlank() && firstUrl.isValidHttpUrl()) {
                items += WebSearchItem(
                    title = text.substringBefore(" - ").take(80),
                    url = firstUrl,
                    snippet = text.normalizeWhitespace(),
                    status = SourceVerificationStatus.FETCHED,
                )
            }
        }
        return items.take(limit)
    }

    companion object {
        private const val MAX_HTML_CHARS = 512_000
    }
}

internal object HtmlParser {

    private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val stripBlocksRegex = Regex(
        "<(script|style|noscript|svg)[^>]*>.*?</\\1>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val tagRegex = Regex("<[^>]+>")
    private val linkRegex = Regex(
        "<a\\s+[^>]*href\\s*=\\s*[\"']([^\"'#]+)[\"'][^>]*>(.*?)</a>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun extractTitle(html: String): String {
        val match = titleRegex.find(html) ?: return ""
        return decodeEntities(match.groupValues[1]).normalizeWhitespace()
    }

    fun extractReadableText(html: String): String {
        val withoutBlocks = stripBlocksRegex.replace(html, " ")
        val withoutTags = tagRegex.replace(withoutBlocks, " ")
        return decodeEntities(withoutTags).normalizeWhitespace()
    }

    fun extractLinks(html: String, baseUrl: String, maxLinks: Int = 50): List<WebLink> {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull()
        val seen = HashSet<String>()
        val results = mutableListOf<WebLink>()

        for (match in linkRegex.findAll(html)) {
            if (results.size >= maxLinks) break
            val rawHref = match.groupValues[1].trim()
            if (rawHref.startsWith("javascript:", ignoreCase = true) ||
                rawHref.startsWith("mailto:", ignoreCase = true)
            ) {
                continue
            }
            val resolved = try {
                baseUri?.resolve(rawHref)?.toString() ?: rawHref
            } catch (_: Throwable) {
                rawHref
            }
            if (!resolved.isValidHttpUrl() || !seen.add(resolved)) continue

            val label = decodeEntities(tagRegex.replace(match.groupValues[2], " "))
                .normalizeWhitespace()
                .ifBlank { resolved }

            results += WebLink(title = label, url = resolved)
        }
        return results
    }

    private fun decodeEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
}
