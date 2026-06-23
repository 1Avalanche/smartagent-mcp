package com.github.mcp.tool.repos

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.model.Owner
import com.github.mcp.github.model.Repository
import com.github.mcp.github.service.GitHubRepositoryService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class GetRepositoryToolTest {

    private val repositoryService = mockk<GitHubRepositoryService>()
    private lateinit var tool: GetRepositoryTool

    @BeforeEach
    fun setUp() {
        tool = GetRepositoryTool(repositoryService)
    }

    private fun repo() = Repository(
        id = 1L, name = "Hello-World", fullName = "octocat/Hello-World",
        owner = Owner("octocat", 1L, "https://avatars.githubusercontent.com/u/1", "User"),
        description = "My first repository", private = false, fork = false,
        htmlUrl = "https://github.com/octocat/Hello-World",
        stargazersCount = 80, forksCount = 9, language = "Kotlin",
        openIssuesCount = 3, defaultBranch = "main",
    )

    @Test
    fun `name is get_repository`() {
        assertEquals("get_repository", tool.name)
    }

    @Test
    fun `all parameters are required`() {
        assertTrue(tool.parameters.all { it.required })
    }

    @Test
    fun `execute returns INVALID_PARAMS when owner missing`() = runTest {
        val result = tool.execute(ToolInput(mapOf("repo" to "Hello-World")))
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when repo missing`() = runTest {
        val result = tool.execute(ToolInput(mapOf("owner" to "octocat")))
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when owner blank`() = runTest {
        val result = tool.execute(ToolInput(mapOf("owner" to "", "repo" to "Hello-World")))
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns success with repository details`() = runTest {
        coEvery { repositoryService.getRepository("octocat", "Hello-World") } returns repo()

        val result = tool.execute(ToolInput(mapOf("owner" to "octocat", "repo" to "Hello-World")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("octocat/Hello-World"))
        assertTrue(content.contains("80"))
        assertTrue(content.contains("main"))
        assertTrue(content.contains("Kotlin"))
    }

    @Test
    fun `execute returns NOT_FOUND error on 404`() = runTest {
        coEvery { repositoryService.getRepository("x", "y") } throws GitHubApiException.NotFound("/repos/x/y")

        val result = tool.execute(ToolInput(mapOf("owner" to "x", "repo" to "y")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.NOT_FOUND, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns RATE_LIMITED error on rate limit`() = runTest {
        coEvery { repositoryService.getRepository(any(), any()) } throws GitHubApiException.RateLimited(120)

        val result = tool.execute(ToolInput(mapOf("owner" to "octocat", "repo" to "Hello-World")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.RATE_LIMITED, (result as ToolResult.Error).code)
        assertTrue(result.message.contains("120"))
    }

    @Test
    fun `execute returns INTERNAL_ERROR on generic GitHub exception`() = runTest {
        coEvery { repositoryService.getRepository(any(), any()) } throws GitHubApiException.ApiError(500, "err")

        val result = tool.execute(ToolInput(mapOf("owner" to "octocat", "repo" to "Hello-World")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INTERNAL_ERROR, (result as ToolResult.Error).code)
    }
}
