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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeleteSavedDocumentToolTest {

    private fun setupReal(): Pair<DocumentServiceImpl, DeleteSavedDocumentTool> {
        val service = DocumentServiceImpl(SQLiteDocumentRepository(":memory:"))
        return service to DeleteSavedDocumentTool(service)
    }

    @Test
    fun `existing document is deleted and returns deleted true`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://example.com", "Title", "Text")

        val result = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(saved.id, json["document_id"]?.jsonPrimitive?.content)
        assertEquals(true, json["deleted"]?.jsonPrimitive?.content?.toBoolean())
    }

    @Test
    fun `document no longer retrievable after deletion`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://example.com", null, "Text")

        tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertNull(service.findById(saved.id))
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
    fun `missing document_id argument returns INVALID_PARAMS error`() = runTest {
        val (_, tool) = setupReal()

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `storage failure returns structured error`() = runTest {
        val service = mockk<DocumentService>()
        coEvery { service.deleteDocument(any()) } throws RuntimeException("DB unavailable")
        val tool = DeleteSavedDocumentTool(service)

        val result = tool.execute(ToolInput(mapOf("document_id" to "some-id")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
        assertEquals(ErrorCode.INTERNAL_ERROR, result.code)
    }

    @Test
    fun `deleting same document twice returns not-found on second call`() = runTest {
        val (service, tool) = setupReal()
        val saved = service.saveDocument("https://example.com", null, "Text")

        tool.execute(ToolInput(mapOf("document_id" to saved.id)))
        val second = tool.execute(ToolInput(mapOf("document_id" to saved.id)))

        assertInstanceOf(ToolResult.Error::class.java, second)
        assertEquals(ErrorCode.NOT_FOUND, (second as ToolResult.Error).code)
    }
}
