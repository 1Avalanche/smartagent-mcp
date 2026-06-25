package com.github.mcp.tool.web

import com.github.mcp.document.repository.SQLiteDocumentRepository
import com.github.mcp.document.service.DocumentService
import com.github.mcp.document.service.DocumentServiceImpl
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GetSavedDocumentToolTest {

    private fun setupReal(): Pair<DocumentServiceImpl, GetSavedDocumentTool> {
        val service = DocumentServiceImpl(SQLiteDocumentRepository(":memory:"))
        return service to GetSavedDocumentTool(service)
    }

    @Test
    fun `existing document returns full content`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://example.com", "The Title", "Full text content here")

        val result = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(saved.id, json["document_id"]?.jsonPrimitive?.content)
        assertEquals("Full text content here", json["text"]?.jsonPrimitive?.content)
    }

    @Test
    fun `non-existing document returns structured not-found error`() = runTest {
        val (_, tool) = setupReal()

        val result = tool.execute(ToolInput(mapOf("document_id" to "does-not-exist")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val error = result as ToolResult.Error
        assertEquals(ErrorCode.NOT_FOUND, error.code)
        val json = Json.parseToJsonElement(error.message).jsonObject
        assertEquals("Document not found", json["error"]?.jsonPrimitive?.content)
        assertEquals("does-not-exist", json["document_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun `retrieved content matches saved content exactly`() = runTest {
        val (service, tool) = setupReal()
        val inputText = "Exact text content with special chars: <>&\"'"
        val saved = service.saveDocument("https://source.com", "Exact Title", inputText)

        val result = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(inputText, json["text"]?.jsonPrimitive?.content)
        assertEquals("https://source.com", json["url"]?.jsonPrimitive?.content)
        assertEquals("Exact Title", json["title"]?.jsonPrimitive?.content)
    }

    @Test
    fun `metadata fields are correct and complete`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://meta.com", "Meta Title", "text")

        val result = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(saved.id, json["document_id"]?.jsonPrimitive?.content)
        assertEquals("Meta Title", json["title"]?.jsonPrimitive?.content)
        assertEquals("https://meta.com", json["url"]?.jsonPrimitive?.content)
        assertEquals(saved.length, json["length"]?.jsonPrimitive?.int)
        assertTrue(json.containsKey("created_at"))
        assertTrue(json["created_at"]?.jsonPrimitive?.content?.isNotBlank() == true)
    }

    @Test
    fun `null title is returned as json null`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://example.com", null, "text without title")

        val result = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(JsonNull, json["title"])
    }

    @Test
    fun `missing document_id argument returns INVALID_PARAMS error`() = runTest {
        val (_, tool) = setupReal()

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `storage failure returns structured error`() = runTest {
        val service = mockk<DocumentService>()
        coEvery { service.findById(any()) } throws RuntimeException("DB unavailable")
        val tool = GetSavedDocumentTool(service)

        val result = tool.execute(ToolInput(mapOf("document_id" to "some-id")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
        assertEquals(ErrorCode.INTERNAL_ERROR, result.code)
    }
}
