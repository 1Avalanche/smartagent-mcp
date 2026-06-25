package com.github.mcp.tool.web

import com.github.mcp.document.service.DocumentService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import java.time.Instant
import kotlin.time.measureTimedValue

class ListSavedDocumentsTool(
    private val documentService: DocumentService,
) : Tool {

    private val log = LoggerFactory.getLogger(ListSavedDocumentsTool::class.java)

    override val name = "list_saved_documents"
    override val description = "List metadata for all saved documents, newest first"
    override val parameters = emptyList<ToolParameter>()

    override suspend fun execute(input: ToolInput): ToolResult {
        return try {
            val (docs, elapsed) = measureTimedValue { documentService.listDocuments() }

            log.info("list_saved_documents: count={} elapsed={}ms", docs.size, elapsed.inWholeMilliseconds)

            val array = JsonArray(docs.map { doc ->
                buildJsonObject {
                    put("document_id", doc.id)
                    put("title", if (doc.title != null) JsonPrimitive(doc.title) else JsonNull)
                    put("url", doc.url)
                    put("created_at", Instant.ofEpochMilli(doc.createdAt).toString())
                    put("length", JsonPrimitive(doc.length))
                }
            })

            ToolResult.Success(buildJsonObject { put("documents", array) }.toString())
        } catch (e: Exception) {
            log.error("list_saved_documents: failed error={}", e.message)
            ToolResult.Error(
                buildJsonObject {
                    put("error", "Failed to list documents")
                    if (e.message != null) put("reason", e.message)
                }.toString(),
                ErrorCode.INTERNAL_ERROR
            )
        }
    }
}
