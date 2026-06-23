package com.github.mcp.tool.issues

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.model.Issue
import com.github.mcp.github.model.Label
import com.github.mcp.github.model.Owner
import com.github.mcp.github.service.GitHubIssueService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ListIssuesToolTest {

    private val issueService = mockk<GitHubIssueService>()
    private lateinit var tool: ListIssuesTool

    @BeforeEach
    fun setUp() {
        tool = ListIssuesTool(issueService)
    }

    private fun issue(number: Int = 1, title: String = "Test issue", labels: List<Label> = emptyList()) = Issue(
        number = number, title = title, state = "open", body = "Body text",
        user = Owner("octocat", 1L, "https://avatars.githubusercontent.com/u/1", "User"),
        labels = labels,
        htmlUrl = "https://github.com/octocat/Hello-World/issues/$number",
        createdAt = "2024-01-01T00:00:00Z",
        updatedAt = "2024-06-01T00:00:00Z",
    )

    private val baseInput = mapOf("owner" to "octocat", "repo" to "Hello-World")

    @Test
    fun `name is list_issues`() {
        assertEquals("list_issues", tool.name)
    }

    @Test
    fun `owner and repo are required parameters`() {
        val required = tool.parameters.filter { it.required }.map { it.name }
        assertTrue(required.containsAll(listOf("owner", "repo")))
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
    fun `execute returns INVALID_PARAMS for unknown state`() = runTest {
        val result = tool.execute(ToolInput(baseInput + mapOf("state" to "pending")))
        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
        assertTrue((result as ToolResult.Error).message.contains("pending"))
    }

    @Test
    fun `execute defaults to open state`() = runTest {
        coEvery { issueService.listIssues(any(), any(), any(), any()) } returns emptyList()

        tool.execute(ToolInput(baseInput))

        coVerify { issueService.listIssues("octocat", "Hello-World", "open", 30) }
    }

    @Test
    fun `execute returns success message when no issues found`() = runTest {
        coEvery { issueService.listIssues(any(), any(), any(), any()) } returns emptyList()

        val result = tool.execute(ToolInput(baseInput))

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertTrue((result as ToolResult.Success).content.contains("No"))
    }

    @Test
    fun `execute returns formatted issue list`() = runTest {
        coEvery { issueService.listIssues(any(), any(), any(), any()) } returns listOf(
            issue(1, "Bug in auth"),
            issue(2, "Add dark mode"),
        )

        val result = tool.execute(ToolInput(baseInput))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("#1"))
        assertTrue(content.contains("Bug in auth"))
        assertTrue(content.contains("#2"))
        assertTrue(content.contains("Add dark mode"))
    }

    @Test
    fun `execute includes label names in output`() = runTest {
        val labels = listOf(Label(1L, "bug", "d73a4a"), Label(2L, "enhancement", "a2eeef"))
        coEvery { issueService.listIssues(any(), any(), any(), any()) } returns listOf(issue(1, labels = labels))

        val result = tool.execute(ToolInput(baseInput))

        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("bug"))
        assertTrue(content.contains("enhancement"))
    }

    @Test
    fun `execute accepts closed and all states`() = runTest {
        coEvery { issueService.listIssues(any(), any(), "closed", any()) } returns emptyList()
        coEvery { issueService.listIssues(any(), any(), "all", any()) } returns emptyList()

        val closedResult = tool.execute(ToolInput(baseInput + mapOf("state" to "closed")))
        val allResult = tool.execute(ToolInput(baseInput + mapOf("state" to "all")))

        assertInstanceOf(ToolResult.Success::class.java, closedResult)
        assertInstanceOf(ToolResult.Success::class.java, allResult)
    }

    @Test
    fun `execute returns NOT_FOUND error when repo missing`() = runTest {
        coEvery { issueService.listIssues(any(), any(), any(), any()) } throws
            GitHubApiException.NotFound("/repos/octocat/missing/issues")

        val result = tool.execute(ToolInput(baseInput))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.NOT_FOUND, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns RATE_LIMITED error on rate limit`() = runTest {
        coEvery { issueService.listIssues(any(), any(), any(), any()) } throws GitHubApiException.RateLimited(30)

        val result = tool.execute(ToolInput(baseInput))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.RATE_LIMITED, (result as ToolResult.Error).code)
    }
}
