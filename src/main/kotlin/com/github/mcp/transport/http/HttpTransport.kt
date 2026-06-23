package com.github.mcp.transport.http

import com.github.mcp.mcp.handler.McpProtocolHandler
import com.github.mcp.mcp.protocol.JsonRpcError
import com.github.mcp.mcp.protocol.JsonRpcRequest
import com.github.mcp.mcp.protocol.JsonRpcResponse
import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.sse.SSE
import io.ktor.server.sse.sse
import io.ktor.sse.ServerSentEvent
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class HttpTransport(
    private val handler: McpProtocolHandler,
    val port: Int = 8080,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    private val log = LoggerFactory.getLogger(HttpTransport::class.java)
    private var server: EmbeddedServer<*, *>? = null

    fun start() {
        server = embeddedServer(CIO, port = port) { configureMcpRoutes(handler, json) }
            .start(wait = false)
        log.info("HttpTransport started on port {}", port)
    }

    fun stop() {
        server?.stop(gracePeriodMillis = 500, timeoutMillis = 2000)
        log.info("HttpTransport stopped")
    }

    companion object {
        const val RPC_PARSE_ERROR = -32700
        const val RPC_INTERNAL_ERROR = -32603
    }
}

internal fun Application.configureMcpRoutes(handler: McpProtocolHandler, json: Json) {
    install(SSE)

    routing {
        post("/mcp") {
            val body = call.receiveText()
            val response = processMcpRequest(body, handler, json)
            call.respondText(json.encodeToString<JsonRpcResponse>(response), ContentType.Application.Json)
        }

        get("/health") {
            call.respondText("""{"status":"ok"}""", ContentType.Application.Json)
        }

        sse("/mcp/stream") {
            // SSE channel open — full bidirectional streaming deferred to Stage 7
            send(ServerSentEvent(data = """{"type":"connected"}""", event = "status"))
        }
    }
}

private suspend fun processMcpRequest(body: String, handler: McpProtocolHandler, json: Json): JsonRpcResponse =
    try {
        val request = json.decodeFromString<JsonRpcRequest>(body)
        handler.handle(request)
    } catch (e: SerializationException) {
        JsonRpcResponse(error = JsonRpcError(code = HttpTransport.RPC_PARSE_ERROR, message = "Parse error"))
    } catch (e: Exception) {
        JsonRpcResponse(error = JsonRpcError(code = HttpTransport.RPC_INTERNAL_ERROR, message = "Internal error"))
    }
