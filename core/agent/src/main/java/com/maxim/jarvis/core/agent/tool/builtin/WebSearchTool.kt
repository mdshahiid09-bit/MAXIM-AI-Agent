package com.maxim.jarvis.core.agent.tool.builtin

import com.maxim.jarvis.core.agent.tool.AgentTool
import com.maxim.jarvis.core.agent.tool.ToolArgsParser
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.int
import com.maxim.jarvis.core.agent.tool.ToolArgsParser.string
import com.maxim.jarvis.core.agent.tool.ToolResult
import com.maxim.jarvis.core.agent.tool.ToolRiskLevel
import com.maxim.jarvis.core.integrations.WebResearchClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Searches DuckDuckGo and Wikipedia or fetches readable web page content via [WebResearchClient].
 */
@Singleton
class WebSearchTool @Inject constructor(
    private val webResearchClient: WebResearchClient,
) : AgentTool {

    override val name: String = "web_search"
    override val description: String =
        "Search the web (DuckDuckGo / Wikipedia) or fetch readable text from a URL."
    override val riskLevel: ToolRiskLevel = ToolRiskLevel.LOW
    override val parametersSchemaJson: String = """
        {
          "type": "object",
          "properties": {
            "query": { "type": "string" },
            "url": { "type": "string" },
            "source": { "type": "string", "enum": ["duckduckgo", "wikipedia", "webpage"] },
            "limit": { "type": "integer", "minimum": 1, "maximum": 10 }
          }
        }
    """.trimIndent()

    override suspend fun execute(argumentsJson: String): ToolResult {
        val args = ToolArgsParser.parseObject(argumentsJson)
        val url = args.string("url")
        val query = args.string("query")
        val source = args.string("source")?.lowercase() ?: if (url != null) "webpage" else "duckduckgo"
        val limit = (args.int("limit") ?: 5).coerceIn(1, 10)

        if (source == "webpage" && url != null) {
            val page = webResearchClient.fetchWebPage(url)
            return if (page.error != null) {
                ToolResult.fail("Failed to fetch $url: ${page.error}")
            } else {
                val snippet = page.readableText.take(2_500)
                ToolResult.ok("Title: ${page.title}\nURL: ${page.url}\n\n$snippet")
            }
        }

        if (query.isNullOrBlank()) {
            return ToolResult.fail("Provide either 'query' for search or 'url' for webpage fetch.")
        }

        val searchResult = if (source == "wikipedia") {
            webResearchClient.searchWikipedia(query, limit)
        } else {
            webResearchClient.searchDuckDuckGo(query, limit)
        }

        if (searchResult.error != null && searchResult.items.isEmpty()) {
            return ToolResult.fail("Search failed (${searchResult.sourceName}): ${searchResult.error}")
        }
        if (searchResult.items.isEmpty()) {
            return ToolResult.ok("No ${searchResult.sourceName} results found for '$query'.")
        }

        val formatted = searchResult.items.joinToString("\n\n") { item ->
            "- ${item.title} (${item.url})\n  ${item.snippet}"
        }
        return ToolResult.ok("${searchResult.sourceName} results for '$query':\n\n$formatted")
    }
}
