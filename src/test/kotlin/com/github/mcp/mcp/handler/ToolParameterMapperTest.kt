package com.github.mcp.mcp.handler

import com.github.mcp.tool.base.ToolParameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToolParameterMapperTest {

    @Test
    fun `schema root type is object`() {
        val schema = ToolParameterMapper.toInputSchema(emptyList())
        assertEquals(JsonPrimitive("object"), schema["type"])
    }

    @Test
    fun `empty parameters produces empty properties and no required`() {
        val schema = ToolParameterMapper.toInputSchema(emptyList())
        val properties = schema["properties"] as JsonObject
        assertTrue(properties.isEmpty())
        assertNull(schema["required"])
    }

    @Test
    fun `required parameter appears in properties and required array`() {
        val params = listOf(ToolParameter("query", "Search query", "string", required = true))
        val schema = ToolParameterMapper.toInputSchema(params)

        val properties = schema["properties"] as JsonObject
        assertNotNull(properties["query"])

        val required = schema["required"] as JsonArray
        assertTrue(required.contains(JsonPrimitive("query")))
    }

    @Test
    fun `optional parameter appears in properties but not in required array`() {
        val params = listOf(ToolParameter("page", "Page number", "string", required = false))
        val schema = ToolParameterMapper.toInputSchema(params)

        val properties = schema["properties"] as JsonObject
        assertNotNull(properties["page"])
        assertNull(schema["required"])
    }

    @Test
    fun `parameter type is preserved in property schema`() {
        val params = listOf(ToolParameter("count", "Item count", "integer", required = true))
        val schema = ToolParameterMapper.toInputSchema(params)

        val properties = schema["properties"] as JsonObject
        val countProp = properties["count"] as JsonObject
        assertEquals(JsonPrimitive("integer"), countProp["type"])
    }

    @Test
    fun `parameter description is preserved in property schema`() {
        val params = listOf(ToolParameter("query", "GitHub search syntax supported", "string", required = true))
        val schema = ToolParameterMapper.toInputSchema(params)

        val properties = schema["properties"] as JsonObject
        val queryProp = properties["query"] as JsonObject
        assertEquals(JsonPrimitive("GitHub search syntax supported"), queryProp["description"])
    }

    @Test
    fun `required array contains only required parameters`() {
        val params = listOf(
            ToolParameter("owner", "Owner", required = true),
            ToolParameter("repo", "Repo name", required = true),
            ToolParameter("state", "State", required = false),
            ToolParameter("page", "Page", required = false),
        )
        val schema = ToolParameterMapper.toInputSchema(params)
        val required = schema["required"] as JsonArray

        assertTrue(required.contains(JsonPrimitive("owner")))
        assertTrue(required.contains(JsonPrimitive("repo")))
        assertFalse(required.contains(JsonPrimitive("state")))
        assertFalse(required.contains(JsonPrimitive("page")))
        assertEquals(2, required.size)
    }

    @Test
    fun `all optional parameters omits required field entirely`() {
        val params = listOf(
            ToolParameter("per_page", "Per page", required = false),
            ToolParameter("page", "Page", required = false),
        )
        val schema = ToolParameterMapper.toInputSchema(params)
        assertNull(schema["required"])
    }

    @Test
    fun `all parameters appear in properties`() {
        val params = listOf(
            ToolParameter("a", "First", required = true),
            ToolParameter("b", "Second", required = false),
            ToolParameter("c", "Third", required = true),
        )
        val schema = ToolParameterMapper.toInputSchema(params)
        val properties = schema["properties"] as JsonObject
        assertEquals(3, properties.size)
        assertNotNull(properties["a"])
        assertNotNull(properties["b"])
        assertNotNull(properties["c"])
    }
}
