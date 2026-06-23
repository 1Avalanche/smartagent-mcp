package com.github.mcp.tool.base

interface Tool {
    val name: String
    val description: String
    val parameters: List<ToolParameter>
    suspend fun execute(input: ToolInput): ToolResult
}
