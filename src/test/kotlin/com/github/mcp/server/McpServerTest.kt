package com.github.mcp.server

import com.github.mcp.mcp.handler.McpProtocolHandler
import com.github.mcp.mcp.protocol.JsonRpcError
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.JsonRpcResponse
import com.github.mcp.mcp.registry.ToolRegistry
import com.github.mcp.tool.base.Tool
import com.github.mcp.transport.base.Transport
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.EOFException

class McpServerTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val transport = mockk<Transport> {
        coJustRun { close() }
        coJustRun { sendMessage(any()) }
    }
    private val handler = mockk<McpProtocolHandler>()
    private val registry = mockk<ToolRegistry> { every { listTools() } returns emptyList() }

    private fun server() = McpServer(transport, handler, registry, json)

    // --- instantiation ---

    @Test
    fun `server can be instantiated`() {
        assertNotNull(server())
    }

    // --- loop termination ---

    @Test
    fun `start exits cleanly when stdin closed (EOFException)`() = runTest {
        coEvery { transport.readMessage() } throws EOFException("stdin closed")

        server().start()

        coVerify { transport.close() }
    }

    @Test
    fun `start skips blank lines`() = runTest {
        coEvery { transport.readMessage() } returnsMany listOf("", "  ", "\t") andThenThrows EOFException()

        server().start()

        coVerify(exactly = 0) { transport.sendMessage(any()) }
    }

    // --- valid request/response ---

    @Test
    fun `start dispatches request to handler and sends response`() = runTest {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/list"}"""
        val mockResponse = JsonRpcResponse(id = JsonPrimitive(1), result = JsonPrimitive("ok"))
        coEvery { transport.readMessage() } returnsMany listOf(request) andThenThrows EOFException()
        coEvery { handler.handle(any()) } returns mockResponse

        server().start()

        coVerify { transport.sendMessage(match { it.contains("\"result\"") }) }
    }

    @Test
    fun `start passes parsed request to handler`() = runTest {
        val request = """{"jsonrpc":"2.0","id":42,"method":"initialize"}"""
        val capturedRequest = slot<JsonRpcRequest>()
        coEvery { transport.readMessage() } returnsMany listOf(request) andThenThrows EOFException()
        coEvery { handler.handle(capture(capturedRequest)) } returns JsonRpcResponse(id = JsonPrimitive(42))

        server().start()

        assertEquals("initialize", capturedRequest.captured.method)
        assertEquals(JsonPrimitive(42), capturedRequest.captured.id)
    }

    // --- parse error ---

    @Test
    fun `start returns parse error on invalid JSON`() = runTest {
        coEvery { transport.readMessage() } returnsMany listOf("not-json") andThenThrows EOFException()

        server().start()

        coVerify { transport.sendMessage(match { it.contains("-32700") }) }
    }

    @Test
    fun `parse error response has no id`() = runTest {
        coEvery { transport.readMessage() } returnsMany listOf("{invalid}") andThenThrows EOFException()
        val sent = slot<String>()
        coEvery { transport.sendMessage(capture(sent)) } returns Unit

        server().start()

        val response = json.decodeFromString<JsonRpcResponse>(sent.captured)
        assertNull(response.id)
        assertNotNull(response.error)
        assertEquals(McpServer.RPC_PARSE_ERROR, response.error!!.code)
    }

    // --- notification (no id) ---

    @Test
    fun `start skips notification messages (no id)`() = runTest {
        val notification = """{"jsonrpc":"2.0","method":"notifications/initialized"}"""
        coEvery { transport.readMessage() } returnsMany listOf(notification) andThenThrows EOFException()

        server().start()

        coVerify(exactly = 0) { handler.handle(any()) }
        coVerify(exactly = 0) { transport.sendMessage(any()) }
    }

    // --- stop ---

    @Test
    fun `stop closes transport`() = runTest {
        server().stop()

        coVerify { transport.close() }
    }

    // --- registry integration ---

    @Test
    fun `start logs tool count from registry`() = runTest {
        val tool = mockk<Tool> { every { name } returns "test-tool" }
        every { registry.listTools() } returns listOf(tool)
        coEvery { transport.readMessage() } throws EOFException()

        server().start()
    }

    // --- error handling ---

    @Test
    fun `handler exception does not crash loop — next message processed`() = runTest {
        val validRequest = """{"jsonrpc":"2.0","id":2,"method":"tools/list"}"""
        coEvery { transport.readMessage() } returnsMany listOf(validRequest, validRequest) andThenThrows EOFException()
        coEvery { handler.handle(any()) }
            .throws(RuntimeException("boom"))
            .andThen(JsonRpcResponse(id = JsonPrimitive(2), error = JsonRpcError(-32601, "nope")))

        server().start()

        coVerify(exactly = 1) { transport.sendMessage(any()) }
    }
}
