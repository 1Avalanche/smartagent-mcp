package com.github.mcp.mcp.registry

import com.github.mcp.tool.base.Tool

class DefaultToolRegistry : ToolRegistry {

    private val tools: MutableMap<String, Tool> = mutableMapOf()

    override fun register(tool: Tool) {
        tools[tool.name] = tool
    }

    override fun lookup(name: String): Tool? = tools[name]

    override fun listTools(): List<Tool> = tools.values.toList()
}
