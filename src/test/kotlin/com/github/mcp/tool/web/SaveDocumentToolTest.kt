package com.github.mcp.tool.web

import com.github.mcp.document.model.Document
import com.github.mcp.document.repository.SQLiteDocumentRepository
import com.github.mcp.document.service.DocumentService
import com.github.mcp.document.service.DocumentServiceImpl
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SaveDocumentToolTest {

    private fun realTool(): SaveDocumentTool {
        val repo = SQLiteDocumentRepository(":memory:")
        return SaveDocumentTool(DocumentServiceImpl(repo))
    }

    @Test
    fun `successful save returns non-empty document_id and path`() = runTest {
        val tool = realTool()

        val result = tool.execute(ToolInput(mapOf(
            "url" to "https://example.com",
            "title" to "Test Title",
            "text" to "Some extracted text"
        )))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        val docId = json["document_id"]?.jsonPrimitive?.content ?: ""
        assertTrue(docId.isNotBlank())
        assertTrue(json.containsKey("path"))
        assertTrue(json.containsKey("created_at"))
    }

    @Test
    fun `stored content matches input exactly without modification`() = runTest {
        val service = mockk<DocumentService>()
        val tool = SaveDocumentTool(service)
        coEvery { service.saveDocument(any(), any(), any()) } returns Document(
            id = "uuid-1", url = "https://example.com", title = "My Title",
            text = "Exact text content unchanged", createdAt = 1000L, length = 28
        )

        tool.execute(ToolInput(mapOf(
            "url" to "https://example.com",
            "title" to "My Title",
            "text" to "Exact text content unchanged"
        )))

        coVerify(exactly = 1) {
            service.saveDocument("https://example.com", "My Title", "Exact text content unchanged")
        }
    }

    @Test
    fun `null title saves correctly`() = runTest {
        val tool = realTool()

        val result = tool.execute(ToolInput(mapOf(
            "url" to "https://example.com",
            "text" to "Text without title"
        )))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val docId = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["document_id"]?.jsonPrimitive?.content ?: ""
        assertTrue(docId.isNotBlank())
    }

    @Test
    fun `storage failure returns structured error response`() = runTest {
        val service = mockk<DocumentService>()
        val tool = SaveDocumentTool(service)
        coEvery { service.saveDocument(any(), any(), any()) } throws RuntimeException("Disk full")

        val result = tool.execute(ToolInput(mapOf(
            "url" to "https://example.com",
            "text" to "Some text"
        )))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
        assertEquals(ErrorCode.INTERNAL_ERROR, result.code)
    }

    @Test
    fun `multiple saves produce unique document_ids`() = runTest {
        val tool = realTool()

        val r1 = tool.execute(ToolInput(mapOf("url" to "https://a.com", "text" to "text one")))
        val r2 = tool.execute(ToolInput(mapOf("url" to "https://b.com", "text" to "text two")))
        val r3 = tool.execute(ToolInput(mapOf("url" to "https://c.com", "text" to "text three")))

        val id1 = Json.parseToJsonElement((r1 as ToolResult.Success).content).jsonObject["document_id"]?.jsonPrimitive?.content
        val id2 = Json.parseToJsonElement((r2 as ToolResult.Success).content).jsonObject["document_id"]?.jsonPrimitive?.content
        val id3 = Json.parseToJsonElement((r3 as ToolResult.Success).content).jsonObject["document_id"]?.jsonPrimitive?.content

        assertNotNull(id1)
        assertNotNull(id2)
        assertNotNull(id3)
        assertNotEquals(id1, id2)
        assertNotEquals(id2, id3)
        assertNotEquals(id1, id3)
    }

    @Test
    fun `missing url argument returns error`() = runTest {
        val tool = realTool()

        val result = tool.execute(ToolInput(mapOf("text" to "some text")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
    }

    @Test
    fun `missing text argument returns error`() = runTest {
        val tool = realTool()

        val result = tool.execute(ToolInput(mapOf("url" to "https://example.com")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
    }
}
