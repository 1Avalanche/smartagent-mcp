package com.github.mcp.mcp.handler

import com.github.mcp.mcp.protocol.McpInitializeResult
import com.github.mcp.mcp.protocol.McpServerInfo
import com.github.mcp.mcp.protocol.McpToolCallResult
import com.github.mcp.mcp.protocol.McpToolsListResult
import com.github.mcp.mcp.registry.ToolRegistry
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DefaultMcpProtocolHandlerTest {

    private val registry = mockk<ToolRegistry>()
    private val json = Json { ignoreUnknownKeys = true }

    private val handler = DefaultMcpProtocolHandler(
        registry = registry,
        serverInfo = McpServerInfo("test-server", "1.0.0"),
        json = json,
    )

    @BeforeEach
    fun setUp() {
        every { registry.listTools() } returns emptyList()
        every { registry.lookup(any()) } returns null
    }

    // --- initialize ---

    @Test
    fun `initialize returns protocol version`() = runTest {
        val response = handler.handle(request("initialize"))

        assertNull(response.error)
        val result = json.decodeFromJsonElement<McpInitializeResult>(response.result!!)
        assertEquals(DefaultMcpProtocolHandler.PROTOCOL_VERSION, result.protocolVersion)
    }

    @Test
    fun `initialize returns configured server info`() = runTest {
        val response = handler.handle(request("initialize"))

        val result = json.decodeFromJsonElement<McpInitializeResult>(response.result!!)
        assertEquals("test-server", result.serverInfo.name)
        assertEquals("1.0.0", result.serverInfo.version)
    }

    @Test
    fun `initialize response preserves request id`() = runTest {
        val response = handler.handle(request("initialize", id = JsonPrimitive(7)))
        assertEquals(JsonPrimitive(7), response.id)
    }

    // --- tools/list ---

    @Test
    fun `tools-list returns empty list when no tools registered`() = runTest {
        every { registry.listTools() } returns emptyList()

        val response = handler.handle(request("tools/list"))

        assertNull(response.error)
        val result = json.decodeFromJsonElement<McpToolsListResult>(response.result!!)
        assertEquals(0, result.tools.size)
    }

    @Test
    fun `tools-list returns tool name and description`() = runTest {
        val tool = toolMock("search_repos", "Search repositories", emptyList())
        every { registry.listTools() } returns listOf(tool)

        val response = handler.handle(request("tools/list"))

        val result = json.decodeFromJsonElement<McpToolsListResult>(response.result!!)
        assertEquals(1, result.tools.size)
        assertEquals("search_repos", result.tools[0].name)
        assertEquals("Search repositories", result.tools[0].description)
    }

    @Test
    fun `tools-list converts parameters to JSON schema`() = runTest {
        val params = listOf(
            ToolParameter("query", "Search query", required = true),
            ToolParameter("page", "Page number", required = false),
        )
        every { registry.listTools() } returns listOf(toolMock("tool", "desc", params))

        val response = handler.handle(request("tools/list"))

        val result = json.decodeFromJsonElement<McpToolsListResult>(response.result!!)
        val schema = result.tools[0].inputSchema
        assertEquals(JsonPrimitive("object"), schema["type"])
        assertNotNull(schema["properties"])
        assertNotNull(schema["required"])
    }

    // --- tools/call ---

    @Test
    fun `tools-call success maps to content with isError=false`() = runTest {
        val tool = toolMock("get_repo", "Get repository", emptyList())
        coEvery { tool.execute(any()) } returns ToolResult.Success("octocat/Hello-World details")
        every { registry.lookup("get_repo") } returns tool

        val params = buildJsonObject {
            put("name", "get_repo")
            put("arguments", buildJsonObject { put("owner", "octocat") })
        }
        val response = handler.handle(request("tools/call", params))

        assertNull(response.error)
        val result = json.decodeFromJsonElement<McpToolCallResult>(response.result!!)
        assertEquals(false, result.isError)
        assertEquals("octocat/Hello-World details", result.content[0].text)
        assertEquals("text", result.content[0].type)
    }

    @Test
    fun `tools-call tool error maps to content with isError=true`() = runTest {
        val tool = toolMock("get_repo", "Get repository", emptyList())
        coEvery { tool.execute(any()) } returns ToolResult.Error("Not found", ErrorCode.NOT_FOUND)
        every { registry.lookup("get_repo") } returns tool

        val params = buildJsonObject {
            put("name", "get_repo")
            put("arguments", buildJsonObject {})
        }
        val response = handler.handle(request("tools/call", params))

        assertNull(response.error)
        val result = json.decodeFromJsonElement<McpToolCallResult>(response.result!!)
        assertEquals(true, result.isError)
        assertEquals("Not found", result.content[0].text)
    }

    @Test
    fun `tools-call unknown tool returns -32602 error`() = runTest {
        every { registry.lookup("nonexistent") } returns null

        val params = buildJsonObject {
            put("name", "nonexistent")
            put("arguments", buildJsonObject {})
        }
        val response = handler.handle(request("tools/call", params))

        assertNull(response.result)
        assertNotNull(response.error)
        assertEquals(DefaultMcpProtocolHandler.RPC_INVALID_PARAMS, response.error!!.code)
    }

    @Test
    fun `tools-call missing params returns -32602 error`() = runTest {
        val response = handler.handle(request("tools/call", null))

        assertNotNull(response.error)
        assertEquals(DefaultMcpProtocolHandler.RPC_INVALID_PARAMS, response.error!!.code)
    }

    @Test
    fun `tools-call passes string arguments to tool`() = runTest {
        var capturedInput: ToolInput? = null
        val tool = toolMock("tool", "desc", emptyList())
        coEvery { tool.execute(any()) } answers {
            capturedInput = firstArg()
            ToolResult.Success("ok")
        }
        every { registry.lookup("tool") } returns tool

        val params = buildJsonObject {
            put("name", "tool")
            put("arguments", buildJsonObject {
                put("owner", "octocat")
                put("repo", "Hello-World")
            })
        }
        handler.handle(request("tools/call", params))

        assertNotNull(capturedInput)
        assertEquals("octocat", capturedInput!!.arguments["owner"])
        assertEquals("Hello-World", capturedInput!!.arguments["repo"])
    }

    // --- unknown method ---

    @Test
    fun `unknown method returns -32601 error`() = runTest {
        val response = handler.handle(request("rpc/unknown"))

        assertNull(response.result)
        assertNotNull(response.error)
        assertEquals(DefaultMcpProtocolHandler.RPC_METHOD_NOT_FOUND, response.error!!.code)
    }

    @Test
    fun `unknown method preserves request id in error response`() = runTest {
        val response = handler.handle(request("unknown", id = JsonPrimitive(99)))
        assertEquals(JsonPrimitive(99), response.id)
    }

    // --- helpers ---

    private fun request(
        method: String,
        params: kotlinx.serialization.json.JsonElement? = null,
        id: kotlinx.serialization.json.JsonElement? = JsonPrimitive(1),
    ) = com.github.mcp.mcp.protocol.JsonRpcRequest(method = method, params = params, id = id)

    private fun toolMock(name: String, description: String, parameters: List<ToolParameter>): Tool =
        mockk {
            every { this@mockk.name } returns name
            every { this@mockk.description } returns description
            every { this@mockk.parameters } returns parameters
        }
}
