package com.github.mcp.mcp.registry

import com.github.mcp.tool.base.Tool
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ToolRegistryTest {

    private lateinit var registry: DefaultToolRegistry

    @BeforeEach
    fun setUp() {
        registry = DefaultToolRegistry()
    }

    @Test
    fun `registry starts empty`() {
        assertTrue(registry.listTools().isEmpty())
    }

    @Test
    fun `lookup returns null for unknown tool`() {
        assertNull(registry.lookup("unknown"))
    }

    @Test
    fun `register and lookup tool by name`() {
        val tool = mockk<Tool> { every { name } returns "list-repos" }
        registry.register(tool)
        assertEquals(tool, registry.lookup("list-repos"))
    }

    @Test
    fun `listTools returns all registered tools`() {
        val tool1 = mockk<Tool> { every { name } returns "tool-a" }
        val tool2 = mockk<Tool> { every { name } returns "tool-b" }
        registry.register(tool1)
        registry.register(tool2)
        assertEquals(2, registry.listTools().size)
    }

    @Test
    fun `registering same name overwrites previous tool`() {
        val first = mockk<Tool> { every { name } returns "tool-x" }
        val second = mockk<Tool> { every { name } returns "tool-x" }
        registry.register(first)
        registry.register(second)
        assertEquals(second, registry.lookup("tool-x"))
        assertEquals(1, registry.listTools().size)
    }
}
