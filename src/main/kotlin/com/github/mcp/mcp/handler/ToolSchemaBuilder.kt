package com.github.mcp.mcp.handler

import com.github.mcp.tool.base.Tool
import kotlinx.serialization.json.JsonObject

object ToolSchemaBuilder {

    fun buildInputSchema(tool: Tool): JsonObject =
        ToolParameterMapper.toInputSchema(tool.parameters)
}
