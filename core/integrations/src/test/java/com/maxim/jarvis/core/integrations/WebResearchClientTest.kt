package com.maxim.jarvis.core.integrations

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WebResearchClientTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val client = WebResearchClient(
        okHttpClient = OkHttpClient(),
        json = json,
        ioDispatcher = UnconfinedTestDispatcher(),
    )

    @Test
    fun `html parser extracts title readable text and resolved links`() {
        val html = """
            <html>
              <head>
                <title>MAXIM &amp; Docs</title>
                <style>body { color: black; }</style>
              </head>
              <body>
                <h1>Welcome</h1>
                <script>console.log('ignored');</script>
                <p>Hello <b>world</b>!</p>
                <a href="/guide">Read Guide</a>
                <a href="https://example.org/ext">External</a>
              </body>
            </html>
        """.trimIndent()

        assertEquals("MAXIM & Docs", HtmlParser.extractTitle(html))
        val text = HtmlParser.extractReadableText(html)
        assertTrue(text.contains("Welcome"))
        assertTrue(text.contains("Hello world !"))
        assertTrue(!text.contains("console.log"))

        val links = HtmlParser.extractLinks(html, baseUrl = "https://maxim.dev/docs")
        assertEquals(2, links.size)
        assertEquals("https://maxim.dev/guide", links[0].url)
        assertEquals("Read Guide", links[0].title)
        assertEquals("https://example.org/ext", links[1].url)
    }

    @Test
    fun `invalid url returns UNAVAILABLE status without throwing`() = runTest {
        val result = client.fetchWebPage("not-a-valid-url")
        assertEquals(SourceVerificationStatus.UNAVAILABLE, result.status)
        assertTrue(result.error != null)
    }

    @Test
    fun `wikipedia and duckduckgo parsers mark sources appropriately`() {
        val wikiJson = """
            {
              "query": {
                "search": [
                  { "title": "Kotlin (programming language)", "snippet": "A <span>modern</span> language" }
                ]
              }
            }
        """.trimIndent()

        val wikiItems = client.parseWikipediaSearchJson(wikiJson)
        assertEquals(1, wikiItems.size)
        assertEquals(SourceVerificationStatus.VERIFIED, wikiItems.first().status)
        assertEquals("A modern language", wikiItems.first().snippet)

        val ddgJson = """
            {
              "Heading": "Android",
              "AbstractText": "Mobile operating system",
              "AbstractURL": "https://www.android.com/",
              "RelatedTopics": [
                { "Text": "Jetpack Compose - Modern UI toolkit", "FirstURL": "https://developer.android.com/compose" }
              ]
            }
        """.trimIndent()

        val ddgItems = client.parseDuckDuckGoJson(ddgJson, limit = 5)
        assertEquals(2, ddgItems.size)
        assertTrue(ddgItems.all { it.status == SourceVerificationStatus.FETCHED })
    }
}
