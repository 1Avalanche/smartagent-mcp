package com.github.mcp.pipeline

import com.github.mcp.document.repository.SQLiteDocumentRepository
import com.github.mcp.document.service.DocumentServiceImpl
import com.github.mcp.mcp.handler.DefaultMcpProtocolHandler
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.McpToolCallResult
import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.tool.web.ExtractTextTool
import com.github.mcp.tool.web.FetchUrlTool
import com.github.mcp.tool.web.SaveDocumentTool
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRedirect
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PipelineEndToEndTest {

    private lateinit var handler: DefaultMcpProtocolHandler
    private lateinit var docService: DocumentServiceImpl
    private val json = Json { ignoreUnknownKeys = true }

    private val testHtml = """
        <html>
          <head><title>Test Page</title></head>
          <body>
            <h1>Hello World</h1>
            <p>This is a test page for MCP pipeline.</p>
          </body>
        </html>
    """.trimIndent()

    @BeforeEach
    fun setup() {
        val mockEngine = MockEngine { _ ->
            respond(
                content = testHtml,
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Type", "text/html")
            )
        }
        val webClient = HttpClient(mockEngine) { install(HttpRedirect) }
        val docRepo = SQLiteDocumentRepository(":memory:")
        docService = DocumentServiceImpl(docRepo)

        val registry = DefaultToolRegistry()
        registry.register(FetchUrlTool(webClient))
        registry.register(ExtractTextTool())
        registry.register(SaveDocumentTool(docService))
        handler = DefaultMcpProtocolHandler(registry)
    }

    @Test
    fun `full pipeline executes without errors and produces document_id`() = runTest {
        val html = step1FetchHtml()
        val (text, title) = step2ExtractText(html)
        val docId = step3SaveDocument("https://example.com", title, text)

        assertTrue(docId.isNotBlank())
    }

    @Test
    fun `fetch_url returns status 200 and html containing expected content`() = runTest {
        val result = callTool("fetch_url", buildJsonObject { put("url", "https://example.com") })

        assertFalse(result.isError)
        val output = parseOutput(result)
        assertEquals(200, output["status"]?.jsonPrimitive?.int)
        val html = output["html"]?.jsonPrimitive?.content ?: ""
        assertTrue(html.contains("Hello World"), "Expected 'Hello World' in fetched html")
        assertTrue(html.contains("Test Page"), "Expected title 'Test Page' in fetched html")
    }

    @Test
    fun `extract_text strips html tags and extracts correct content`() = runTest {
        val html = step1FetchHtml()
        val extractOutput = callTool("extract_text", buildJsonObject { put("html", html) })

        assertFalse(extractOutput.isError)
        val output = parseOutput(extractOutput)
        val text = output["text"]?.jsonPrimitive?.content ?: ""
        assertEquals("Test Page", output["title"]?.jsonPrimitive?.content)
        assertTrue(text.contains("Hello World"), "Expected 'Hello World' in extracted text")
        assertTrue(text.contains("test page"), "Expected 'test page' in extracted text")
        assertFalse(text.contains("<h1>"), "HTML tags must be stripped")
        assertFalse(text.contains("<p>"), "HTML tags must be stripped")
    }

    @Test
    fun `save_document persists content and db record matches input`() = runTest {
        val html = step1FetchHtml()
        val (text, title) = step2ExtractText(html)
        val docId = step3SaveDocument("https://example.com", title, text)

        val stored = docService.findById(docId)
        assertNotNull(stored)
        assertEquals("https://example.com", stored!!.url)
        assertEquals(text, stored.text)
        assertEquals(title, stored.title)
    }

    @Test
    fun `save_document output has document_id, path, and created_at`() = runTest {
        val html = step1FetchHtml()
        val (text, title) = step2ExtractText(html)

        val saveArgs = buildJsonObject {
            put("url", "https://example.com")
            put("text", text)
            if (title != null) put("title", title)
        }
        val saveResult = callTool("save_document", saveArgs)

        assertFalse(saveResult.isError)
        val output = parseOutput(saveResult)
        val docId = output["document_id"]?.jsonPrimitive?.content ?: ""
        assertTrue(docId.isNotBlank())
        assertTrue(output.containsKey("path"))
        assertTrue(output.containsKey("created_at"))
    }

    // ── pipeline step helpers ──────────────────────────────────────────────────

    private suspend fun step1FetchHtml(): String {
        val result = callTool("fetch_url", buildJsonObject { put("url", "https://example.com") })
        assertFalse(result.isError, "fetch_url failed: ${result.content.firstOrNull()?.text}")
        return parseOutput(result)["html"]?.jsonPrimitive?.content
            ?: error("fetch_url output missing 'html'")
    }

    private suspend fun step2ExtractText(html: String): Pair<String, String?> {
        val result = callTool("extract_text", buildJsonObject { put("html", html) })
        assertFalse(result.isError, "extract_text failed: ${result.content.firstOrNull()?.text}")
        val output = parseOutput(result)
        val text = output["text"]?.jsonPrimitive?.content ?: error("extract_text output missing 'text'")
        val title = output["title"]?.let { if (it == JsonNull) null else it.jsonPrimitive.content }
        return text to title
    }

    private suspend fun step3SaveDocument(url: String, title: String?, text: String): String {
        val args = buildJsonObject {
            put("url", url)
            put("text", text)
            if (title != null) put("title", title)
        }
        val result = callTool("save_document", args)
        assertFalse(result.isError, "save_document failed: ${result.content.firstOrNull()?.text}")
        return parseOutput(result)["document_id"]?.jsonPrimitive?.content
            ?: error("save_document output missing 'document_id'")
    }

    private suspend fun callTool(name: String, arguments: JsonObject): McpToolCallResult {
        val params = buildJsonObject {
            put("name", name)
            put("arguments", arguments)
        }
        val response = handler.handle(JsonRpcRequest(method = "tools/call", params = params))
        assertNull(response.error, "JSON-RPC error calling $name: ${response.error?.message}")
        return json.decodeFromJsonElement(response.result!!)
    }

    private fun parseOutput(result: McpToolCallResult): JsonObject =
        Json.parseToJsonElement(result.content.first().text).jsonObject
}
