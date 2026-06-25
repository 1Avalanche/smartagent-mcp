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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PipelineContractTest {

    private lateinit var handler: DefaultMcpProtocolHandler
    private val json = Json { ignoreUnknownKeys = true }

    private val sampleHtml = """
        <html><head><title>Sample Title</title></head>
        <body><p>Sample content here.</p></body></html>
    """.trimIndent()

    @BeforeEach
    fun setup() {
        val mockEngine = MockEngine { _ ->
            respond(
                content = sampleHtml,
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Type", "text/html")
            )
        }
        val webClient = HttpClient(mockEngine) { install(HttpRedirect) }
        val docRepo = SQLiteDocumentRepository(":memory:")
        val docService = DocumentServiceImpl(docRepo)

        val registry = DefaultToolRegistry()
        registry.register(FetchUrlTool(webClient))
        registry.register(ExtractTextTool())
        registry.register(SaveDocumentTool(docService))
        handler = DefaultMcpProtocolHandler(registry)
    }

    // ── fetch_url output contract ──────────────────────────────────────────────

    @Test
    fun `fetch_url output contains html field required by extract_text`() = runTest {
        val output = toolOutput("fetch_url", buildJsonObject { put("url", "https://example.com") })

        assertTrue(output.containsKey("url"), "missing 'url'")
        assertTrue(output.containsKey("final_url"), "missing 'final_url'")
        assertTrue(output.containsKey("status"), "missing 'status'")
        assertTrue(output.containsKey("html"), "'html' field missing — breaks extract_text input")
    }

    @Test
    fun `fetch_url html field is a non-blank string`() = runTest {
        val output = toolOutput("fetch_url", buildJsonObject { put("url", "https://example.com") })

        val html = output["html"]
        assertInstanceOf(JsonPrimitive::class.java, html, "'html' must be a JsonPrimitive")
        assertTrue((html as JsonPrimitive).isString, "'html' must be a string")
        assertTrue(html.content.isNotBlank(), "'html' must not be blank")
    }

    @Test
    fun `fetch_url status field is an integer`() = runTest {
        val output = toolOutput("fetch_url", buildJsonObject { put("url", "https://example.com") })

        val status = output["status"]?.jsonPrimitive?.int
        assertFalse(status == null, "status must be an integer")
    }

    // ── extract_text output contract ───────────────────────────────────────────

    @Test
    fun `extract_text output contains text field required by save_document`() = runTest {
        val output = toolOutput("extract_text", buildJsonObject { put("html", sampleHtml) })

        assertTrue(output.containsKey("title"), "missing 'title'")
        assertTrue(output.containsKey("text"), "'text' field missing — breaks save_document input")
        assertTrue(output.containsKey("length"), "missing 'length'")
    }

    @Test
    fun `extract_text text field is a string`() = runTest {
        val output = toolOutput("extract_text", buildJsonObject { put("html", sampleHtml) })

        val text = output["text"]
        assertInstanceOf(JsonPrimitive::class.java, text, "'text' must be a JsonPrimitive")
        assertTrue((text as JsonPrimitive).isString, "'text' must be a string")
    }

    @Test
    fun `extract_text length field equals actual text character count`() = runTest {
        val output = toolOutput("extract_text", buildJsonObject { put("html", sampleHtml) })

        val text = output["text"]?.jsonPrimitive?.content ?: ""
        val length = output["length"]?.jsonPrimitive?.int ?: -1
        assertEquals(text.length, length, "length must equal text.length")
    }

    @Test
    fun `extract_text title is null when no title tag present`() = runTest {
        val noTitleHtml = "<html><body><p>No title</p></body></html>"
        val output = toolOutput("extract_text", buildJsonObject { put("html", noTitleHtml) })

        assertEquals(JsonNull, output["title"], "title must be JsonNull when no <title> tag")
    }

    // ── save_document output contract ──────────────────────────────────────────

    @Test
    fun `save_document output contains document_id, path, and created_at`() = runTest {
        val output = toolOutput("save_document", buildJsonObject {
            put("url", "https://example.com")
            put("text", "Some content")
        })

        assertTrue(output.containsKey("document_id"), "missing 'document_id'")
        assertTrue(output.containsKey("path"), "missing 'path'")
        assertTrue(output.containsKey("created_at"), "missing 'created_at'")
    }

    @Test
    fun `save_document document_id is a non-blank string`() = runTest {
        val output = toolOutput("save_document", buildJsonObject {
            put("url", "https://example.com")
            put("text", "Content")
        })

        val docId = output["document_id"]?.jsonPrimitive?.content ?: ""
        assertTrue(docId.isNotBlank(), "document_id must not be blank")
    }

    // ── cross-tool data flow contracts ─────────────────────────────────────────

    @Test
    fun `fetch_url html output pipes directly into extract_text without transformation`() = runTest {
        val fetchOutput = toolOutput("fetch_url", buildJsonObject { put("url", "https://example.com") })
        val html = fetchOutput["html"]?.jsonPrimitive?.content ?: ""

        val extractResult = callTool("extract_text", buildJsonObject { put("html", html) })

        assertFalse(extractResult.isError, "extract_text must accept fetch_url 'html' output as-is")
    }

    @Test
    fun `extract_text text output pipes directly into save_document without transformation`() = runTest {
        val extractOutput = toolOutput("extract_text", buildJsonObject { put("html", sampleHtml) })
        val text = extractOutput["text"]?.jsonPrimitive?.content ?: ""

        val saveResult = callTool("save_document", buildJsonObject {
            put("url", "https://example.com")
            put("text", text)
        })

        assertFalse(saveResult.isError, "save_document must accept extract_text 'text' output as-is")
    }

    @Test
    fun `null title from extract_text does not break save_document`() = runTest {
        val noTitleHtml = "<html><body><p>No title here</p></body></html>"
        val extractOutput = toolOutput("extract_text", buildJsonObject { put("html", noTitleHtml) })
        assertEquals(JsonNull, extractOutput["title"])
        val text = extractOutput["text"]?.jsonPrimitive?.content ?: ""

        val saveResult = callTool("save_document", buildJsonObject {
            put("url", "https://example.com")
            put("text", text)
            // title intentionally omitted
        })

        assertFalse(saveResult.isError, "save_document must work without title")
        val docId = parseOutput(saveResult)["document_id"]?.jsonPrimitive?.content ?: ""
        assertTrue(docId.isNotBlank())
    }

    // ── error response contract ────────────────────────────────────────────────

    @Test
    fun `fetch_url error response is structured json with url and error fields`() = runTest {
        val result = callTool("fetch_url", buildJsonObject { put("url", "not-a-url") })

        assertTrue(result.isError, "Expected isError=true for invalid url")
        val errorJson = Json.parseToJsonElement(result.content.first().text).jsonObject
        assertTrue(errorJson.containsKey("url"), "error response must include 'url'")
        assertTrue(errorJson.containsKey("error"), "error response must include 'error'")
    }

    @Test
    fun `extract_text error response is structured json with error field`() = runTest {
        val result = callTool("extract_text", buildJsonObject { put("html", "") })

        assertTrue(result.isError, "Expected isError=true for empty html")
        val errorJson = Json.parseToJsonElement(result.content.first().text).jsonObject
        assertTrue(errorJson.containsKey("error"), "error response must include 'error'")
    }

    @Test
    fun `save_document error response is structured json with error field`() = runTest {
        val result = callTool("save_document", buildJsonObject { put("url", "https://example.com") })

        assertTrue(result.isError, "Expected isError=true for missing text")
        val errorJson = Json.parseToJsonElement(result.content.first().text).jsonObject
        assertTrue(errorJson.containsKey("error"), "error response must include 'error'")
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private suspend fun toolOutput(name: String, arguments: JsonObject): JsonObject {
        val result = callTool(name, arguments)
        assertFalse(result.isError, "$name returned error: ${result.content.firstOrNull()?.text}")
        return parseOutput(result)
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
