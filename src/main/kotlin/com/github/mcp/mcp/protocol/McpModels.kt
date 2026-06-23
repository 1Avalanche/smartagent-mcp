package com.github.mcp.mcp.protocol

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class McpServerInfo(
    val name: String,
    val version: String,
)

@Serializable
data class McpToolsCapability(
    val listChanged: Boolean? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class McpCapabilities(
    @EncodeDefault val tools: McpToolsCapability = McpToolsCapability(),
)

@Serializable
data class McpInitializeResult(
    val protocolVersion: String,
    val capabilities: McpCapabilities,
    val serverInfo: McpServerInfo,
)

@Serializable
data class McpToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: JsonObject,
)

@Serializable
data class McpToolsListResult(
    val tools: List<McpToolDefinition>,
)

@Serializable
data class McpToolCallParams(
    val name: String,
    val arguments: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class McpTextContent(
    val type: String = "text",
    val text: String,
)

@Serializable
data class McpToolCallResult(
    val content: List<McpTextContent>,
    val isError: Boolean = false,
)
