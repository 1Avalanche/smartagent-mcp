package com.github.mcp.mcp.handler

import com.github.mcp.mcp.protocol.JsonRpcError
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.JsonRpcResponse
import com.github.mcp.mcp.protocol.McpCapabilities
import com.github.mcp.mcp.protocol.McpInitializeResult
import com.github.mcp.mcp.protocol.McpServerInfo
import com.github.mcp.mcp.protocol.McpTextContent
import com.github.mcp.mcp.protocol.McpToolCallParams
import com.github.mcp.mcp.protocol.McpToolCallResult
import com.github.mcp.mcp.protocol.McpToolDefinition
import com.github.mcp.mcp.protocol.McpToolsListResult
import com.github.mcp.mcp.registry.ToolRegistry
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import org.slf4j.LoggerFactory

class DefaultMcpProtocolHandler(
    private val registry: ToolRegistry,
    private val serverInfo: McpServerInfo = McpServerInfo(name = "github-mcp-server", version = "0.1.0"),
    private val json: Json = Json { ignoreUnknownKeys = true },
) : McpProtocolHandler {

    private val log = LoggerFactory.getLogger(DefaultMcpProtocolHandler::class.java)

    override suspend fun handle(request: JsonRpcRequest): JsonRpcResponse {
        log.debug("Handling method={} id={}", request.method, request.id)
        return when (request.method) {
            "initialize" -> handleInitialize(request)
            "tools/list" -> handleToolsList(request)
            "tools/call" -> handleToolsCall(request)
            else -> {
                log.warn("Unknown method: {}", request.method)
                errorResponse(request.id, RPC_METHOD_NOT_FOUND, "Method not found: ${request.method}")
            }
        }
    }

    private fun handleInitialize(request: JsonRpcRequest): JsonRpcResponse {
        val result = McpInitializeResult(
            protocolVersion = PROTOCOL_VERSION,
            capabilities = McpCapabilities(),
            serverInfo = serverInfo,
        )
        return successResponse(request.id, json.encodeToJsonElement(result))
    }

    private fun handleToolsList(request: JsonRpcRequest): JsonRpcResponse {
        val definitions = registry.listTools().map { tool ->
            McpToolDefinition(
                name = tool.name,
                description = tool.description,
                inputSchema = ToolParameterMapper.toInputSchema(tool.parameters),
            )
        }
        return successResponse(request.id, json.encodeToJsonElement(McpToolsListResult(definitions)))
    }

    private suspend fun handleToolsCall(request: JsonRpcRequest): JsonRpcResponse {
        val params = try {
            request.params
                ?.let { json.decodeFromJsonElement<McpToolCallParams>(it) }
                ?: return errorResponse(request.id, RPC_INVALID_PARAMS, "Missing params for tools/call")
        } catch (e: Exception) {
            return errorResponse(request.id, RPC_INVALID_PARAMS, "Invalid params: ${e.message}")
        }

        val tool = registry.lookup(params.name)
            ?: return errorResponse(request.id, RPC_INVALID_PARAMS, "Unknown tool: ${params.name}")

        val toolInput = ToolInput(arguments = params.arguments.toStringMap())
        val toolResult = tool.execute(toolInput)

        val mcpResult = McpToolCallResult(
            content = listOf(McpTextContent(text = toolResult.text())),
            isError = toolResult is ToolResult.Error,
        )
        return successResponse(request.id, json.encodeToJsonElement(mcpResult))
    }

    private fun ToolResult.text(): String = when (this) {
        is ToolResult.Success -> content
        is ToolResult.Error -> message
    }

    private fun JsonObject.toStringMap(): Map<String, String> =
        entries.associate { (key, value) ->
            key to when (value) {
                is JsonPrimitive -> value.content
                else -> value.toString()
            }
        }

    private fun successResponse(id: JsonElement?, result: JsonElement): JsonRpcResponse =
        JsonRpcResponse(id = id, result = result)

    private fun errorResponse(id: JsonElement?, code: Int, message: String): JsonRpcResponse =
        JsonRpcResponse(id = id, error = JsonRpcError(code = code, message = message))

    companion object {
        const val PROTOCOL_VERSION = "2024-11-05"

        const val RPC_METHOD_NOT_FOUND = -32601
        const val RPC_INVALID_PARAMS = -32602
        const val RPC_INTERNAL_ERROR = -32603
    }
}
