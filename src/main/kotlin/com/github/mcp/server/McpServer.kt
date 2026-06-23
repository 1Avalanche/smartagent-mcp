package com.github.mcp.server

import com.github.mcp.mcp.handler.McpProtocolHandler
import com.github.mcp.mcp.protocol.JsonRpcError
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.JsonRpcResponse
import com.github.mcp.mcp.registry.ToolRegistry
import com.github.mcp.transport.base.Transport
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.EOFException

class McpServer(
    private val transport: Transport,
    private val handler: McpProtocolHandler,
    private val registry: ToolRegistry,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    private val log = LoggerFactory.getLogger(McpServer::class.java)

    suspend fun start() {
        log.info("McpServer starting — registered tools: {}", registry.listTools().size)
        while (true) {
            val line = try {
                transport.readMessage()
            } catch (e: EOFException) {
                log.info("stdin closed, shutting down")
                break
            }
            if (line.isBlank()) continue
            processLine(line)
        }
        stop()
    }

    private suspend fun processLine(line: String) {
        try {
            val request = json.decodeFromString<JsonRpcRequest>(line)
            if (request.id == null) {
                log.debug("Notification received, method={}", request.method)
                return
            }
            val response = handler.handle(request)
            transport.sendMessage(json.encodeToString<JsonRpcResponse>(response))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SerializationException) {
            log.warn("Parse error: {}", e.message)
            val response = JsonRpcResponse(error = JsonRpcError(code = RPC_PARSE_ERROR, message = "Parse error"))
            transport.sendMessage(json.encodeToString<JsonRpcResponse>(response))
        } catch (e: Exception) {
            log.error("Unexpected error processing message", e)
        }
    }

    suspend fun stop() {
        log.info("McpServer stopping")
        transport.close()
    }

    companion object {
        const val RPC_PARSE_ERROR = -32700
    }
}
