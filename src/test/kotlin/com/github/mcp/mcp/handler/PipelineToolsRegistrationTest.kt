package com.github.mcp.mcp.handler

import com.github.mcp.document.service.DocumentService
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.McpToolsListResult
import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.tool.web.ExtractTextTool
import com.github.mcp.tool.web.FetchUrlTool
import com.github.mcp.tool.web.SaveDocumentTool
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PipelineToolsRegistrationTest {

    private lateinit var handler: DefaultMcpProtocolHandler
    private val json = Json { ignoreUnknownKeys = true }

    @BeforeEach
    fun setup() {
        val registry = DefaultToolRegistry()
        registry.register(FetchUrlTool(HttpClient(MockEngine { _ -> respond("", HttpStatusCode.OK) })))
        registry.register(ExtractTextTool())
        registry.register(SaveDocumentTool(mockk<DocumentService>()))
        handler = DefaultMcpProtocolHandler(registry)
    }

    @Test
    fun `tools-list includes all three pipeline tools`() = runTest {
        val response = handler.handle(JsonRpcRequest(method = "tools/list"))

        assertNull(response.error)
        val result = json.decodeFromJsonElement<McpToolsListResult>(response.result!!)
        val names = result.tools.map { it.name }

        assertTrue(names.contains("fetch_url"), "fetch_url not registered")
        assertTrue(names.contains("extract_text"), "extract_text not registered")
        assertTrue(names.contains("save_document"), "save_document not registered")
    }

    @Test
    fun `fetch_url schema has url as required string property`() = runTest {
        val schema = toolSchema("fetch_url")

        assertEquals("object", schema["type"]?.jsonPrimitive?.content)
        val props = schema["properties"]?.jsonObject ?: error("no properties")
        assertTrue(props.containsKey("url"))
        assertEquals("string", props["url"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        assertRequired(schema, "url")
    }

    @Test
    fun `extract_text schema has html as required string property`() = runTest {
        val schema = toolSchema("extract_text")

        assertEquals("object", schema["type"]?.jsonPrimitive?.content)
        val props = schema["properties"]?.jsonObject ?: error("no properties")
        assertTrue(props.containsKey("html"))
        assertEquals("string", props["html"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        assertRequired(schema, "html")
    }

    @Test
    fun `save_document schema has url and text required, title optional`() = runTest {
        val schema = toolSchema("save_document")

        assertEquals("object", schema["type"]?.jsonPrimitive?.content)
        val props = schema["properties"]?.jsonObject ?: error("no properties")
        assertTrue(props.containsKey("url"))
        assertTrue(props.containsKey("title"))
        assertTrue(props.containsKey("text"))

        assertRequired(schema, "url")
        assertRequired(schema, "text")
        assertNotRequired(schema, "title")
    }

    @Test
    fun `each pipeline tool has non-blank description`() = runTest {
        val response = handler.handle(JsonRpcRequest(method = "tools/list"))
        val tools = json.decodeFromJsonElement<McpToolsListResult>(response.result!!).tools
        val pipeline = tools.filter { it.name in setOf("fetch_url", "extract_text", "save_document") }

        assertEquals(3, pipeline.size)
        pipeline.forEach { tool ->
            assertTrue(tool.description.isNotBlank(), "${tool.name} has blank description")
        }
    }

    @Test
    fun `no duplicate tool names in registry`() = runTest {
        val response = handler.handle(JsonRpcRequest(method = "tools/list"))
        val tools = json.decodeFromJsonElement<McpToolsListResult>(response.result!!).tools
        val names = tools.map { it.name }

        assertEquals(names.size, names.toSet().size, "Duplicate tool names found: $names")
    }

    private suspend fun toolSchema(toolName: String): JsonObject {
        val response = handler.handle(JsonRpcRequest(method = "tools/list"))
        val tools = json.decodeFromJsonElement<McpToolsListResult>(response.result!!).tools
        return tools.first { it.name == toolName }.inputSchema
    }

    private fun assertRequired(schema: JsonObject, field: String) {
        val required = schema["required"]?.jsonArray?.map { (it as JsonPrimitive).content } ?: emptyList()
        assertTrue(required.contains(field), "$field should be required but required=$required")
    }

    private fun assertNotRequired(schema: JsonObject, field: String) {
        val required = schema["required"]?.jsonArray?.map { (it as JsonPrimitive).content } ?: emptyList()
        assertTrue(!required.contains(field), "$field should NOT be required but required=$required")
    }
}
