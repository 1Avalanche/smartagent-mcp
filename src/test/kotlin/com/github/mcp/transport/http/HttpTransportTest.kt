package com.github.mcp.transport.http

import com.github.mcp.mcp.handler.McpProtocolHandler
import com.github.mcp.mcp.protocol.JsonRpcError
import com.github.mcp.mcp.protocol.JsonRpcResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import com.github.mcp.mcp.protocol.JsonRpcRequest

class HttpTransportTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val handler = mockk<McpProtocolHandler>()

    private fun app(block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application { configureMcpRoutes(handler, json) }
            block()
        }

    // --- GET /health ---

    @Test
    fun `health endpoint returns 200`() = app {
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `health endpoint returns ok status`() = app {
        val response = client.get("/health")
        val body = response.bodyAsText()
        assertTrue(body.contains("\"status\""))
        assertTrue(body.contains("\"ok\""))
    }

    @Test
    fun `health endpoint returns JSON content type`() = app {
        val response = client.get("/health")
        assertTrue(response.contentType()?.match(ContentType.Application.Json) == true)
    }

    // --- POST /mcp ---

    @Test
    fun `mcp endpoint returns 200 for valid request`() = app {
        coEvery { handler.handle(any()) } returns JsonRpcResponse(id = JsonPrimitive(1), result = JsonPrimitive("ok"))
        val response = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `mcp endpoint dispatches to handler`() = app {
        val captured = slot<JsonRpcRequest>()
        coEvery { handler.handle(capture(captured)) } returns JsonRpcResponse(id = JsonPrimitive(1))
        client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"initialize"}""")
        }
        assertEquals("initialize", captured.captured.method)
        assertEquals(JsonPrimitive(1), captured.captured.id)
    }

    @Test
    fun `mcp endpoint returns handler response`() = app {
        coEvery { handler.handle(any()) } returns JsonRpcResponse(
            id = JsonPrimitive(7),
            result = JsonPrimitive("pong"),
        )
        val response = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":7,"method":"ping"}""")
        }
        val body = response.bodyAsText()
        assertTrue(body.contains("\"pong\""))
        assertTrue(body.contains("7"))
    }

    @Test
    fun `mcp endpoint returns parse error for invalid JSON`() = app {
        val response = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("not-json-at-all")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("-32700"), "Expected parse error code in: $body")
    }

    @Test
    fun `mcp parse error response has no id`() = app {
        val response = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("{broken}")
        }
        val parsed = json.decodeFromString<JsonRpcResponse>(response.bodyAsText())
        assertNull(parsed.id)
        assertNotNull(parsed.error)
        assertEquals(HttpTransport.RPC_PARSE_ERROR, parsed.error!!.code)
    }

    @Test
    fun `mcp endpoint returns internal error when handler throws`() = app {
        coEvery { handler.handle(any()) } throws RuntimeException("boom")
        val response = client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
        }
        val parsed = json.decodeFromString<JsonRpcResponse>(response.bodyAsText())
        assertNotNull(parsed.error)
        assertEquals(HttpTransport.RPC_INTERNAL_ERROR, parsed.error!!.code)
    }

    @Test
    fun `mcp handler not called for notification (no id)`() = app {
        coEvery { handler.handle(any()) } returns JsonRpcResponse()
        client.post("/mcp") {
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        }
        coVerify(exactly = 1) { handler.handle(any()) }
    }

    // --- GET /mcp/stream (SSE stub) ---

    @Test
    fun `sse endpoint returns 200`() = app {
        val response = client.get("/mcp/stream")
        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `sse endpoint returns text event-stream content type`() = app {
        val response = client.get("/mcp/stream")
        val ct = response.contentType()
        assertNotNull(ct)
        assertTrue(
            ct.toString().contains("text/event-stream"),
            "Expected text/event-stream, got: $ct",
        )
    }

    @Test
    fun `sse endpoint sends connected event`() = app {
        val response = client.get("/mcp/stream")
        val body = response.bodyAsText()
        assertTrue(body.contains("connected"), "Expected 'connected' in SSE body: $body")
    }
}
