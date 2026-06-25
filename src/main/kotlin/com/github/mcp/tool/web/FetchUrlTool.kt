package com.github.mcp.tool.web

import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.slf4j.LoggerFactory
import kotlin.time.measureTimedValue

class FetchUrlTool(
    private val httpClient: HttpClient,
) : Tool {

    private val log = LoggerFactory.getLogger(FetchUrlTool::class.java)

    override val name = "fetch_url"
    override val description = "Fetch HTML content from a URL via HTTP GET, following redirects"
    override val parameters = listOf(
        ToolParameter(name = "url", description = "URL to fetch (must include scheme, e.g. https://)")
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val url = input.arguments["url"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: url", ErrorCode.INVALID_PARAMS)

        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return buildError(url, "Invalid URL: must start with http:// or https://", null, ErrorCode.INVALID_PARAMS)
        }

        log.info("fetch_url requested: url={}", url)

        return try {
            val (response, elapsed) = measureTimedValue { httpClient.get(url) }
            val finalUrl = response.call.request.url.toString()
            val status = response.status.value
            val html = response.bodyAsText()

            log.info("fetch_url complete: status={} finalUrl={} elapsed={}ms", status, finalUrl, elapsed.inWholeMilliseconds)

            ToolResult.Success(
                buildJsonObject {
                    put("url", url)
                    put("final_url", finalUrl)
                    put("status", status)
                    put("html", html)
                }.toString()
            )
        } catch (e: Exception) {
            log.error("fetch_url failed: url={} error={}", url, e.message)
            buildError(url, e.message ?: "Unknown error", null, ErrorCode.INTERNAL_ERROR)
        }
    }

    private fun buildError(url: String, error: String, status: Int?, code: ErrorCode): ToolResult.Error {
        val json = buildJsonObject {
            put("url", url)
            put("error", error)
            if (status != null) put("status", status)
        }
        return ToolResult.Error(json.toString(), code)
    }
}
