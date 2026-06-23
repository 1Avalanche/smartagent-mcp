package com.github.mcp.tool

import com.github.mcp.github.model.Owner
import com.github.mcp.github.model.Repository
import com.github.mcp.github.model.SearchRepositoriesResult
import com.github.mcp.github.service.GitHubRepositoryService
import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import com.github.mcp.tool.repos.ListRepositoriesTool
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ToolExecutionFlowTest {

    private val repositoryService = mockk<GitHubRepositoryService>()

    @Test
    fun `registry lookup then execute returns success`() = runTest {
        val registry = DefaultToolRegistry()
        registry.register(ListRepositoriesTool(repositoryService))

        coEvery { repositoryService.searchRepositories(any(), any(), any()) } returns SearchRepositoriesResult(
            totalCount = 0, incompleteResults = false, items = emptyList(),
        )

        val tool = registry.lookup("list_repositories")
        val result = tool?.execute(ToolInput(mapOf("query" to "kotlin")))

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
        registry.register(ListRepositoriesTool(repositoryService))

        val tools = registry.listTools()

        assertEquals(1, tools.size)
        assertEquals("list_repositories", tools[0].name)
    }

    @Test
    fun `tool execute without registry works directly`() = runTest {
        val tool = ListRepositoriesTool(repositoryService)
        coEvery { repositoryService.searchRepositories("test", 30, 1) } returns SearchRepositoriesResult(
            totalCount = 1,
            incompleteResults = false,
            items = listOf(
                Repository(
                    id = 1L, name = "test-repo", fullName = "user/test-repo",
                    owner = Owner("user", 1L, "https://avatars.githubusercontent.com/u/1", "User"),
                    private = false, fork = false,
                    htmlUrl = "https://github.com/user/test-repo",
                    stargazersCount = 5, forksCount = 0, openIssuesCount = 0, defaultBranch = "main",
                ),
            ),
        )

        val result = tool.execute(ToolInput(mapOf("query" to "test")))

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertEquals(true, content.contains("user/test-repo"))
    }
}
