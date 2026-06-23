package com.github.mcp.mcp.protocol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JsonRpcModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    // --- JsonRpcRequest ---

    @Test
    fun `request serializes with jsonrpc 2-0`() {
        val request = JsonRpcRequest(method = "tools/list", id = JsonPrimitive(1))
        val text = json.encodeToString(request)
        assertTrue(text.contains("\"jsonrpc\":\"2.0\""))
    }

    @Test
    fun `request serializes method and id`() {
        val request = JsonRpcRequest(method = "tools/call", id = JsonPrimitive(42))
        val text = json.encodeToString(request)
        assertTrue(text.contains("\"method\":\"tools/call\""))
        assertTrue(text.contains("42"))
    }

    @Test
    fun `request deserializes from JSON string`() {
        val input = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        val request = json.decodeFromString<JsonRpcRequest>(input)
        assertEquals("tools/list", request.method)
        assertEquals(JsonPrimitive(1), request.id)
    }

    @Test
    fun `request without id deserializes with null id`() {
        val input = """{"jsonrpc":"2.0","method":"initialize"}"""
        val request = json.decodeFromString<JsonRpcRequest>(input)
        assertNull(request.id)
    }

    @Test
    fun `request with params deserializes params`() {
        val input = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"get_repo"}}"""
        val request = json.decodeFromString<JsonRpcRequest>(input)
        assertNotNull(request.params)
    }

    // --- JsonRpcResponse ---

    @Test
    fun `response with result serializes correctly`() {
        val response = JsonRpcResponse(id = JsonPrimitive(1), result = JsonPrimitive("ok"))
        val text = json.encodeToString(response)
        assertTrue(text.contains("\"result\":\"ok\""))
        assertTrue(text.contains("\"jsonrpc\":\"2.0\""))
    }

    @Test
    fun `response with error serializes error code and message`() {
        val response = JsonRpcResponse(
            id = JsonPrimitive(1),
            error = JsonRpcError(code = -32601, message = "Method not found"),
        )
        val text = json.encodeToString(response)
        assertTrue(text.contains("-32601"))
        assertTrue(text.contains("Method not found"))
    }

    @Test
    fun `response with object result round-trips`() {
        val result = buildJsonObject { put("protocolVersion", "2024-11-05") }
        val response = JsonRpcResponse(id = JsonPrimitive(1), result = result)
        val text = json.encodeToString(response)
        assertTrue(text.contains("2024-11-05"))
    }

    // --- JsonRpcError ---

    @Test
    fun `error code and message are preserved`() {
        val error = JsonRpcError(code = -32602, message = "Invalid params")
        assertEquals(-32602, error.code)
        assertEquals("Invalid params", error.message)
    }

    @Test
    fun `error serializes code as number`() {
        val error = JsonRpcError(code = -32603, message = "Internal error")
        val text = json.encodeToString(error)
        assertTrue(text.contains("-32603"))
    }

    // --- McpModels round-trip ---

    @Test
    fun `McpToolCallResult serializes isError field`() {
        val result = McpToolCallResult(
            content = listOf(McpTextContent(text = "something went wrong")),
            isError = true,
        )
        val text = json.encodeToString(result)
        assertTrue(text.contains("\"isError\":true"))
        assertTrue(text.contains("something went wrong"))
    }

    @Test
    fun `McpTextContent type defaults to text`() {
        val content = McpTextContent(text = "hello")
        assertEquals("text", content.type)
    }

    // --- McpCapabilities serialization (MCP spec compliance) ---

    @Test
    fun `McpCapabilities serializes tools key even when empty`() {
        val capabilities = McpCapabilities()
        val text = json.encodeToString(capabilities)
        assertTrue(text.contains("\"tools\""), "tools key must be present for MCP Inspector: $text")
    }

    @Test
    fun `McpCapabilities tools serializes as empty object when no listChanged`() {
        val capabilities = McpCapabilities()
        val text = json.encodeToString(capabilities)
        assertTrue(text.contains("\"tools\":{}"), "Expected tools:{} in: $text")
    }

    @Test
    fun `McpCapabilities tools includes listChanged when set`() {
        val capabilities = McpCapabilities(tools = McpToolsCapability(listChanged = true))
        val text = json.encodeToString(capabilities)
        assertTrue(text.contains("\"listChanged\":true"), "Expected listChanged in: $text")
    }

    @Test
    fun `McpInitializeResult serializes capabilities tools key`() {
        val result = McpInitializeResult(
            protocolVersion = "2024-11-05",
            capabilities = McpCapabilities(),
            serverInfo = McpServerInfo("test", "1.0"),
        )
        val text = json.encodeToString(result)
        assertTrue(text.contains("\"tools\""), "tools key missing from initialize result: $text")
        assertTrue(text.contains("\"capabilities\""), "capabilities missing from initialize result: $text")
    }
}
