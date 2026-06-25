package com.github.mcp.tool.web

import com.github.mcp.document.model.Document
import com.github.mcp.document.repository.SQLiteDocumentRepository
import com.github.mcp.document.service.DocumentService
import com.github.mcp.document.service.DocumentServiceImpl
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ListSavedDocumentsToolTest {

    private fun realTool(): ListSavedDocumentsTool {
        val repo = SQLiteDocumentRepository(":memory:")
        return ListSavedDocumentsTool(DocumentServiceImpl(repo))
    }

    @Test
    fun `empty storage returns empty documents array`() = runTest {
        val service = mockk<DocumentService>()
        coEvery { service.listDocuments() } returns emptyList()
        val tool = ListSavedDocumentsTool(service)

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        val docs = json["documents"]?.jsonArray ?: error("missing 'documents'")
        assertEquals(0, docs.size)
    }

    @Test
    fun `single saved document appears in list with correct metadata`() = runTest {
        val tool = realTool()
        val service = DocumentServiceImpl(SQLiteDocumentRepository(":memory:"))
        val saved = service.saveDocument("https://example.com", "My Title", "Some text content")
        val listTool = ListSavedDocumentsTool(service)

        val result = listTool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val docs = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["documents"]?.jsonArray ?: error("missing 'documents'")
        assertEquals(1, docs.size)
        val doc = docs[0].jsonObject
        assertEquals(saved.id, doc["document_id"]?.jsonPrimitive?.content)
        assertEquals("My Title", doc["title"]?.jsonPrimitive?.content)
        assertEquals("https://example.com", doc["url"]?.jsonPrimitive?.content)
        assertEquals(saved.length, doc["length"]?.jsonPrimitive?.int)
        assertTrue(doc.containsKey("created_at"))
    }

    @Test
    fun `multiple saved documents all appear in list`() = runTest {
        val service = DocumentServiceImpl(SQLiteDocumentRepository(":memory:"))
        service.saveDocument("https://a.com", "A", "text a")
        service.saveDocument("https://b.com", "B", "text b")
        service.saveDocument("https://c.com", "C", "text c")
        val tool = ListSavedDocumentsTool(service)

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val docs = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["documents"]?.jsonArray ?: error("missing 'documents'")
        assertEquals(3, docs.size)
        val urls = docs.map { it.jsonObject["url"]?.jsonPrimitive?.content }
        assertTrue(urls.containsAll(listOf("https://a.com", "https://b.com", "https://c.com")))
    }

    @Test
    fun `documents returned in newest-first order`() = runTest {
        val service = mockk<DocumentService>()
        val older = Document(id = "id-1", url = "https://old.com", title = null, text = "old", createdAt = 1000L, length = 3)
        val newer = Document(id = "id-2", url = "https://new.com", title = null, text = "new", createdAt = 2000L, length = 3)
        coEvery { service.listDocuments() } returns listOf(newer, older)
        val tool = ListSavedDocumentsTool(service)

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val docs = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["documents"]?.jsonArray ?: error("missing 'documents'")
        assertEquals("id-2", docs[0].jsonObject["document_id"]?.jsonPrimitive?.content)
        assertEquals("id-1", docs[1].jsonObject["document_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun `list does not include text field in metadata`() = runTest {
        val service = DocumentServiceImpl(SQLiteDocumentRepository(":memory:"))
        service.saveDocument("https://example.com", null, "Full document text content")
        val tool = ListSavedDocumentsTool(service)

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val doc = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["documents"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: error("no documents")
        assertTrue(!doc.containsKey("text"), "list must not expose full text")
    }

    @Test
    fun `storage failure returns structured error`() = runTest {
        val service = mockk<DocumentService>()
        coEvery { service.listDocuments() } throws RuntimeException("DB unavailable")
        val tool = ListSavedDocumentsTool(service)

        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
    }
}
