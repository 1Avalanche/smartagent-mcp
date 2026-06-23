package com.github.mcp.mcp.registry

import com.github.mcp.tool.base.Tool

interface ToolRegistry {
    fun register(tool: Tool)
    fun lookup(name: String): Tool?
    fun listTools(): List<Tool>
}
