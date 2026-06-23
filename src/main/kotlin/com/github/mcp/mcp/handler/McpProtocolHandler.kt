package com.github.mcp.mcp.handler

import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.JsonRpcResponse

interface McpProtocolHandler {
    suspend fun handle(request: JsonRpcRequest): JsonRpcResponse
}
