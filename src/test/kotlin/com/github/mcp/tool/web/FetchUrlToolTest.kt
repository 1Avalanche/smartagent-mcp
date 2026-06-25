package com.github.mcp.tool.web

import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRedirect
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.ConnectException

class FetchUrlToolTest {

    @Test
    fun `successful fetch returns structured JSON with url, final_url, status, html`() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                content = "<html><body>Hello World</body></html>",
                status = HttpStatusCode.OK,
                headers = headersOf("Content-Type", "text/html")
            )
        }
        val tool = FetchUrlTool(HttpClient(mockEngine) { install(HttpRedirect) })

        val result = tool.execute(ToolInput(mapOf("url" to "https://example.com")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals("https://example.com", json["url"]?.jsonPrimitive?.content)
        assertEquals(200, json["status"]?.jsonPrimitive?.int)
        assertTrue(json["html"]?.jsonPrimitive?.content?.contains("Hello World") == true)
        assertTrue(json.containsKey("final_url"))
    }

    @Test
    fun `redirect follows and final_url reflects destination`() = runTest {
        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath.contains("old")) {
                respond(
                    content = "",
                    status = HttpStatusCode.MovedPermanently,
                    headers = headersOf("Location", "https://example.com/new")
                )
            } else {
                respond(
                    content = "<html>New page</html>",
                    status = HttpStatusCode.OK,
                    headers = headersOf("Content-Type", "text/html")
                )
            }
        }
        val tool = FetchUrlTool(HttpClient(mockEngine) { install(HttpRedirect) })

        val result = tool.execute(ToolInput(mapOf("url" to "https://example.com/old")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals("https://example.com/old", json["url"]?.jsonPrimitive?.content)
        assertEquals("https://example.com/new", json["final_url"]?.jsonPrimitive?.content)
        assertEquals(200, json["status"]?.jsonPrimitive?.int)
    }

    @Test
    fun `network error returns structured error response`() = runTest {
        val mockEngine = MockEngine { _ -> throw ConnectException("Connection refused") }
        val tool = FetchUrlTool(HttpClient(mockEngine))

        val result = tool.execute(ToolInput(mapOf("url" to "https://unreachable.test")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertEquals("https://unreachable.test", json["url"]?.jsonPrimitive?.content)
        assertTrue(json.containsKey("error"))
        assertEquals(ErrorCode.INTERNAL_ERROR, result.code)
    }

    @Test
    fun `non-200 response returns success with correct status and html`() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                content = "<html>Not Found</html>",
                status = HttpStatusCode.NotFound,
                headers = headersOf("Content-Type", "text/html")
            )
        }
        val tool = FetchUrlTool(HttpClient(mockEngine) { install(HttpRedirect) })

        val result = tool.execute(ToolInput(mapOf("url" to "https://example.com/missing")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(404, json["status"]?.jsonPrimitive?.int)
        assertTrue(json["html"]?.jsonPrimitive?.content?.contains("Not Found") == true)
    }

    @Test
    fun `missing url argument returns INVALID_PARAMS error`() = runTest {
        val tool = FetchUrlTool(HttpClient(MockEngine { _ -> respond("", HttpStatusCode.OK) }))

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `url without host returns INVALID_PARAMS error`() = runTest {
        val tool = FetchUrlTool(HttpClient(MockEngine { _ -> respond("", HttpStatusCode.OK) }))

        val result = tool.execute(ToolInput(mapOf("url" to "not-a-url")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val error = result as ToolResult.Error
        assertEquals(ErrorCode.INVALID_PARAMS, error.code)
        val json = Json.parseToJsonElement(error.message).jsonObject
        assertEquals("not-a-url", json["url"]?.jsonPrimitive?.content)
        assertTrue(json.containsKey("error"))
    }
}
