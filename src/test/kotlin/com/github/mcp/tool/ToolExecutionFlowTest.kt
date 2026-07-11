package com.github.mcp.tool

import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import com.github.mcp.tool.web.ExtractTextTool
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ToolExecutionFlowTest {

    @Test
    fun `registry lookup then execute returns success`() = runTest {
        val registry = DefaultToolRegistry()
        registry.register(ExtractTextTool())

        val tool = registry.lookup("extract_text")
        val result = tool?.execute(ToolInput(mapOf("html" to "<p>hello</p>")))

        assertInstanceOf(ToolResult.Success::class.java, result)
    }

    @Test
    fun `registry lookup unknown tool returns null`() {
        val registry = DefaultToolRegistry()
        assertNull(registry.lookup("nonexistent_tool"))
    }

    @Test
    fun `registry listTools reflects registered tools`() {
        val registry = DefaultToolRegistry()
        registry.register(ExtractTextTool())

        val tools = registry.listTools()

        assertEquals(1, tools.size)
        assertEquals("extract_text", tools[0].name)
    }

    @Test
    fun `tool execute without registry works directly`() = runTest {
        val tool = ExtractTextTool()
        val result = tool.execute(ToolInput(mapOf("html" to "<p>hello world</p>")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertEquals(true, content.contains("hello world"))
    }
}
