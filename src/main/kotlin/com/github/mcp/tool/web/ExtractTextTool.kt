package com.github.mcp.tool.web

import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jsoup.Jsoup
import org.slf4j.LoggerFactory
import kotlin.time.measureTimedValue

class ExtractTextTool : Tool {

    private val log = LoggerFactory.getLogger(ExtractTextTool::class.java)

    override val name = "extract_text"
    override val description = "Extract clean readable text from raw HTML content"
    override val parameters = listOf(
        ToolParameter(name = "html", description = "Raw HTML content to extract text from")
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val html = input.arguments["html"]?.takeIf { it.isNotBlank() }
            ?: return buildError("Empty or missing HTML input", "html argument is blank or not provided")

        log.info("extract_text: input_size={} chars", html.length)

        return try {
            val (extracted, elapsed) = measureTimedValue { extract(html) }
            val (title, text) = extracted

            log.info("extract_text: title_present={} text_length={} elapsed={}ms",
                title != null, text.length, elapsed.inWholeMilliseconds)

            ToolResult.Success(
                buildJsonObject {
                    put("title", if (title != null) JsonPrimitive(title) else JsonNull)
                    put("text", text)
                    put("length", JsonPrimitive(text.length))
                }.toString()
            )
        } catch (e: Exception) {
            log.error("extract_text: failed error={}", e.message)
            buildError("Text extraction failed", e.message)
        }
    }

    private fun extract(html: String): Pair<String?, String> {
        val doc = Jsoup.parse(html)
        val title = doc.title().takeIf { it.isNotBlank() }

        doc.select("script, style, nav, footer").remove()

        val rawText = doc.body()?.text() ?: doc.text()
        val text = rawText
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_TEXT_LENGTH)

        return Pair(title, text)
    }

    private fun buildError(error: String, reason: String?): ToolResult.Error {
        val json = buildJsonObject {
            put("error", error)
            if (reason != null) put("reason", reason)
        }
        return ToolResult.Error(json.toString(), ErrorCode.INVALID_PARAMS)
    }

    companion object {
        const val MAX_TEXT_LENGTH = 100_000
    }
}
