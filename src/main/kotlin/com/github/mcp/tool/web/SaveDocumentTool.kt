package com.github.mcp.tool.web

import com.github.mcp.document.service.DocumentService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import java.time.Instant
import kotlin.time.measureTimedValue

class SaveDocumentTool(
    private val documentService: DocumentService,
) : Tool {

    private val log = LoggerFactory.getLogger(SaveDocumentTool::class.java)

    override val name = "save_document"
    override val description = "Persist extracted document content to SQLite storage"
    override val parameters = listOf(
        ToolParameter(name = "url", description = "Source URL of the document"),
        ToolParameter(name = "title", description = "Document title", required = false),
        ToolParameter(name = "text", description = "Extracted text content to store"),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val url = input.arguments["url"]?.takeIf { it.isNotBlank() }
            ?: return buildError("Missing required argument: url", "url is blank or not provided")
        val text = input.arguments["text"]?.takeIf { it.isNotBlank() }
            ?: return buildError("Missing required argument: text", "text is blank or not provided")
        val title = input.arguments["title"]

        log.info("save_document: url={} text_length={}", url, text.length)

        return try {
            val (doc, elapsed) = measureTimedValue { documentService.saveDocument(url, title, text) }

            log.info("save_document: document_id={} url={} text_length={} elapsed={}ms",
                doc.id, doc.url, doc.length, elapsed.inWholeMilliseconds)

            ToolResult.Success(
                buildJsonObject {
                    put("document_id", doc.id)
                    put("path", "sqlite:documents/${doc.id}")
                    put("created_at", Instant.ofEpochMilli(doc.createdAt).toString())
                }.toString()
            )
        } catch (e: Exception) {
            log.error("save_document: failed url={} error={}", url, e.message)
            buildError("Failed to save document", e.message)
        }
    }

    private fun buildError(error: String, reason: String?): ToolResult.Error {
        val json = buildJsonObject {
            put("error", error)
            if (reason != null) put("reason", reason)
        }
        return ToolResult.Error(json.toString(), ErrorCode.INTERNAL_ERROR)
    }
}
