package com.github.mcp.mcp.handler

import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToolSchemaBuilderTest {

    @Test
    fun `schema root type is object`() {
        val schema = ToolSchemaBuilder.buildInputSchema(tool(emptyList()))
        assertEquals(JsonPrimitive("object"), schema["type"])
    }

    @Test
    fun `tool with no parameters produces empty properties and no required`() {
        val schema = ToolSchemaBuilder.buildInputSchema(tool(emptyList()))
        val properties = schema["properties"] as JsonObject
        assertTrue(properties.isEmpty())
        assertNull(schema["required"])
    }

    @Test
    fun `required parameter appears in properties and required array`() {
        val params = listOf(ToolParameter("owner", "Repository owner", "string", required = true))
        val schema = ToolSchemaBuilder.buildInputSchema(tool(params))

        assertNotNull((schema["properties"] as JsonObject)["owner"])
        val required = schema["required"] as JsonArray
        assertTrue(required.contains(JsonPrimitive("owner")))
    }

    @Test
    fun `optional parameter appears in properties but not in required array`() {
        val params = listOf(ToolParameter("page", "Page number", "string", required = false))
        val schema = ToolSchemaBuilder.buildInputSchema(tool(params))

        assertNotNull((schema["properties"] as JsonObject)["page"])
        assertNull(schema["required"])
    }

    @Test
    fun `string type maps to string in schema`() {
        val schema = ToolSchemaBuilder.buildInputSchema(tool(listOf(ToolParameter("q", "Query", "string"))))
        val prop = (schema["properties"] as JsonObject)["q"] as JsonObject
        assertEquals(JsonPrimitive("string"), prop["type"])
    }

    @Test
    fun `integer type maps to integer in schema`() {
        val schema = ToolSchemaBuilder.buildInputSchema(tool(listOf(ToolParameter("count", "Count", "integer"))))
        val prop = (schema["properties"] as JsonObject)["count"] as JsonObject
        assertEquals(JsonPrimitive("integer"), prop["type"])
    }

    @Test
    fun `boolean type maps to boolean in schema`() {
        val schema = ToolSchemaBuilder.buildInputSchema(tool(listOf(ToolParameter("flag", "Flag", "boolean"))))
        val prop = (schema["properties"] as JsonObject)["flag"] as JsonObject
        assertEquals(JsonPrimitive("boolean"), prop["type"])
    }

    @Test
    fun `required array contains only required parameters`() {
        val params = listOf(
            ToolParameter("owner", "Owner", required = true),
            ToolParameter("repo", "Repo", required = true),
            ToolParameter("state", "State", required = false),
        )
        val schema = ToolSchemaBuilder.buildInputSchema(tool(params))
        val required = schema["required"] as JsonArray

        assertEquals(2, required.size)
        assertTrue(required.contains(JsonPrimitive("owner")))
        assertTrue(required.contains(JsonPrimitive("repo")))
    }

    @Test
    fun `description preserved in property schema`() {
        val params = listOf(ToolParameter("query", "GitHub search syntax supported", "string"))
        val schema = ToolSchemaBuilder.buildInputSchema(tool(params))
        val prop = (schema["properties"] as JsonObject)["query"] as JsonObject
        assertEquals(JsonPrimitive("GitHub search syntax supported"), prop["description"])
    }

    @Test
    fun `all parameters appear in properties`() {
        val params = listOf(
            ToolParameter("a", "First", required = true),
            ToolParameter("b", "Second", required = false),
            ToolParameter("c", "Third", required = true),
        )
        val properties = (ToolSchemaBuilder.buildInputSchema(tool(params))["properties"] as JsonObject)
        assertEquals(3, properties.size)
    }

    private fun tool(parameters: List<ToolParameter>): Tool = object : Tool {
        override val name = "test_tool"
        override val description = "Test tool"
        override val parameters = parameters
        override suspend fun execute(input: ToolInput): ToolResult = ToolResult.Success("ok")
    }
}
