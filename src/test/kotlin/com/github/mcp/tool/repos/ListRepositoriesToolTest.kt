package com.github.mcp.tool.repos

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.model.Owner
import com.github.mcp.github.model.Repository
import com.github.mcp.github.model.SearchRepositoriesResult
import com.github.mcp.github.service.GitHubRepositoryService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ListRepositoriesToolTest {

    private val repositoryService = mockk<GitHubRepositoryService>()
    private lateinit var tool: ListRepositoriesTool

    @BeforeEach
    fun setUp() {
        tool = ListRepositoriesTool(repositoryService)
    }

    private fun owner() = Owner("octocat", 1L, "https://avatars.githubusercontent.com/u/1", "User")

    private fun repo(name: String = "Hello-World") = Repository(
        id = 1L, name = name, fullName = "octocat/$name", owner = owner(),
        description = "Test repository", private = false, fork = false,
        htmlUrl = "https://github.com/octocat/$name",
        stargazersCount = 100, forksCount = 10, language = "Kotlin",
        openIssuesCount = 5, defaultBranch = "main",
    )

    private fun searchResult(vararg repos: Repository) = SearchRepositoriesResult(
        totalCount = repos.size, incompleteResults = false, items = repos.toList(),
    )

    @Test
    fun `name is list_repositories`() {
        assertEquals("list_repositories", tool.name)
    }

    @Test
    fun `parameters declares query as required`() {
        val queryParam = tool.parameters.find { it.name == "query" }
        assertNotNull(queryParam)
        assertTrue(queryParam!!.required)
    }

    @Test
    fun `parameters declares per_page and page as optional`() {
        val optional = tool.parameters.filter { !it.required }.map { it.name }
        assertTrue(optional.containsAll(listOf("per_page", "page")))
    }

    @Test
    fun `execute returns INVALID_PARAMS when query missing`() = runTest {
        val result = tool.execute(ToolInput())
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when query blank`() = runTest {
        val result = tool.execute(ToolInput(mapOf("query" to "   ")))
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns success with formatted repository list`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } returns searchResult(repo())

        val result = tool.execute(ToolInput(mapOf("query" to "kotlin")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("octocat/Hello-World"))
        assertTrue(content.contains("100"))
        assertTrue(content.contains("https://github.com/octocat/Hello-World"))
    }

    @Test
    fun `execute passes default perPage and page to service`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } returns searchResult()

        tool.execute(ToolInput(mapOf("query" to "kotlin")))

        coVerify { repositoryService.searchRepositories("kotlin", 30, 1) }
    }

    @Test
    fun `execute clamps per_page above 100 to 100`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } returns searchResult()

        tool.execute(ToolInput(mapOf("query" to "kotlin", "per_page" to "999")))

        coVerify { repositoryService.searchRepositories("kotlin", 100, 1) }
    }

    @Test
    fun `execute clamps per_page below 1 to 1`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } returns searchResult()

        tool.execute(ToolInput(mapOf("query" to "kotlin", "per_page" to "-5")))

        coVerify { repositoryService.searchRepositories("kotlin", 1, 1) }
    }

    @Test
    fun `execute returns RATE_LIMITED error on rate limit`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } throws GitHubApiException.RateLimited(45)

        val result = tool.execute(ToolInput(mapOf("query" to "kotlin")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.RATE_LIMITED, (result as ToolResult.Error).code)
        assertTrue(result.message.contains("45"))
    }

    @Test
    fun `execute returns INTERNAL_ERROR on generic GitHub exception`() = runTest {
        coEvery { repositoryService.searchRepositories(any(), any(), any()) } throws
            GitHubApiException.ApiError(500, "Internal Server Error")

        val result = tool.execute(ToolInput(mapOf("query" to "kotlin")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INTERNAL_ERROR, (result as ToolResult.Error).code)
    }
}
