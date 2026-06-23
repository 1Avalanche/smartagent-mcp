package com.github.mcp.tool.base

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ToolInputValidatorTest {

    @Test
    fun `all required args present returns Valid`() {
        val tool = tool(listOf(
            ToolParameter("owner", "Owner", required = true),
            ToolParameter("repo", "Repo", required = true),
        ))
        val result = ToolInputValidator.validate(tool, ToolInput(mapOf("owner" to "octocat", "repo" to "Hello-World")))
        assertEquals(ValidationResult.Valid, result)
    }

    @Test
    fun `missing required arg returns Invalid with that arg name`() {
        val tool = tool(listOf(ToolParameter("owner", "Owner", required = true)))
        val result = ToolInputValidator.validate(tool, ToolInput(emptyMap()))
        assertTrue(result is ValidationResult.Invalid)
        assertEquals(listOf("owner"), (result as ValidationResult.Invalid).missing)
    }

    @Test
    fun `multiple missing required args all listed`() {
        val tool = tool(listOf(
            ToolParameter("owner", "Owner", required = true),
            ToolParameter("repo", "Repo", required = true),
        ))
        val result = ToolInputValidator.validate(tool, ToolInput(emptyMap()))
        assertTrue(result is ValidationResult.Invalid)
        assertEquals(listOf("owner", "repo"), (result as ValidationResult.Invalid).missing)
    }

    @Test
    fun `optional arg missing returns Valid`() {
        val tool = tool(listOf(
            ToolParameter("owner", "Owner", required = true),
            ToolParameter("page", "Page", required = false),
        ))
        val result = ToolInputValidator.validate(tool, ToolInput(mapOf("owner" to "octocat")))
        assertEquals(ValidationResult.Valid, result)
    }

    @Test
    fun `blank string for required arg counts as missing`() {
        val tool = tool(listOf(ToolParameter("query", "Query", required = true)))
        val result = ToolInputValidator.validate(tool, ToolInput(mapOf("query" to "  ")))
        assertTrue(result is ValidationResult.Invalid)
        assertEquals(listOf("query"), (result as ValidationResult.Invalid).missing)
    }

    @Test
    fun `empty string for required arg counts as missing`() {
        val tool = tool(listOf(ToolParameter("query", "Query", required = true)))
        val result = ToolInputValidator.validate(tool, ToolInput(mapOf("query" to "")))
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun `no parameters always returns Valid`() {
        val tool = tool(emptyList())
        val result = ToolInputValidator.validate(tool, ToolInput(emptyMap()))
        assertEquals(ValidationResult.Valid, result)
    }

    private fun tool(parameters: List<ToolParameter>): Tool = object : Tool {
        override val name = "test_tool"
        override val description = "Test"
        override val parameters = parameters
        override suspend fun execute(input: ToolInput): ToolResult = ToolResult.Success("ok")
    }
}
