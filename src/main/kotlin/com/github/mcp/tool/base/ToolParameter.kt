package com.github.mcp.tool.base

data class ToolParameter(
    val name: String,
    val description: String,
    val type: String = "string",
    val required: Boolean = true,
)
