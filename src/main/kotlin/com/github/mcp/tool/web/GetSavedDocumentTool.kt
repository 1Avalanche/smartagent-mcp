package com.github.mcp.tool.web

import com.github.mcp.document.service.DocumentService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import java.time.Instant
import kotlin.time.measureTimedValue

class GetSavedDocumentTool(
    private val documentService: DocumentService,
) : Tool {

    private val log = LoggerFactory.getLogger(GetSavedDocumentTool::class.java)

    override val name = "get_saved_document"
    override val description = "Retrieve a previously saved document by its ID"
    override val parameters = listOf(
        ToolParameter(name = "document_id", description = "ID of the document to retrieve")
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val documentId = input.arguments["document_id"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error(
                buildJsonObject {
                    put("error", "Missing required argument: document_id")
                }.toString(),
                ErrorCode.INVALID_PARAMS
            )

        log.info("get_saved_document: document_id={}", documentId)

        return try {
            val (doc, elapsed) = measureTimedValue { documentService.findById(documentId) }

            if (doc == null) {
                log.info("get_saved_document: not found document_id={} elapsed={}ms", documentId, elapsed.inWholeMilliseconds)
                return ToolResult.Error(
                    buildJsonObject {
                        put("error", "Document not found")
                        put("document_id", documentId)
                    }.toString(),
                    ErrorCode.NOT_FOUND
                )
            }

            log.info("get_saved_document: found document_id={} length={} elapsed={}ms", documentId, doc.length, elapsed.inWholeMilliseconds)

            ToolResult.Success(
                buildJsonObject {
                    put("document_id", doc.id)
                    put("title", if (doc.title != null) JsonPrimitive(doc.title) else JsonNull)
                    put("url", doc.url)
                    put("text", doc.text)
                    put("created_at", Instant.ofEpochMilli(doc.createdAt).toString())
                    put("length", JsonPrimitive(doc.length))
                }.toString()
            )
        } catch (e: Exception) {
            log.error("get_saved_document: failed document_id={} error={}", documentId, e.message)
            ToolResult.Error(
                buildJsonObject {
                    put("error", "Failed to retrieve document")
                    if (e.message != null) put("reason", e.message)
                }.toString(),
                ErrorCode.INTERNAL_ERROR
            )
        }
    }
}
