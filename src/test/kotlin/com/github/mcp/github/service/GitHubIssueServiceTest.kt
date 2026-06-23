package com.github.mcp.github.service

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.client.GitHubHttpClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class GitHubIssueServiceTest {

    private val client = mockk<GitHubHttpClient>()
    private lateinit var service: GitHubIssueServiceImpl

    @BeforeEach
    fun setUp() {
        service = GitHubIssueServiceImpl(client)
    }

    // language=JSON
    private val issueJson = """
        {
            "number": 1347,
            "title": "Found a bug",
            "state": "open",
            "body": "I'm having a problem with this.",
            "user": { "login": "octocat", "id": 1, "avatar_url": "https://avatars.githubusercontent.com/u/1", "type": "User" },
            "labels": [],
            "html_url": "https://github.com/octocat/Hello-World/issues/1347",
            "created_at": "2011-04-22T13:33:48Z",
            "updated_at": "2011-04-22T13:33:48Z"
        }
    """.trimIndent()

    @Test
    fun `listIssues deserializes response`() = runTest {
        coEvery { client.get(any(), any()) } returns "[$issueJson]"

        val result = service.listIssues("octocat", "Hello-World")

        assertEquals(1, result.size)
        assertEquals(1347, result[0].number)
        assertEquals("Found a bug", result[0].title)
        assertEquals("open", result[0].state)
    }

    @Test
    fun `listIssues passes state and perPage params`() = runTest {
        coEvery { client.get(any(), any()) } returns "[]"

        service.listIssues("octocat", "Hello-World", state = "closed", perPage = 50)

        coVerify {
            client.get(
                eq("/repos/octocat/Hello-World/issues"),
                match { it["state"] == "closed" && it["per_page"] == "50" },
            )
        }
    }

    @Test
    fun `getIssue deserializes single issue`() = runTest {
        coEvery { client.get(eq("/repos/octocat/Hello-World/issues/1347"), any()) } returns issueJson

        val result = service.getIssue("octocat", "Hello-World", 1347)

        assertEquals(1347, result.number)
        assertEquals("Found a bug", result.title)
        assertEquals("octocat", result.user?.login)
    }

    @Test
    fun `getIssue propagates NotFound`() = runTest {
        coEvery { client.get(any(), any()) } throws GitHubApiException.NotFound("/repos/x/y/issues/999")

        var caught: GitHubApiException.NotFound? = null
        try {
            service.getIssue("x", "y", 999)
        } catch (e: GitHubApiException.NotFound) {
            caught = e
        }
        assertNotNull(caught)
    }

    @Test
    fun `listIssues returns empty list for repo with no issues`() = runTest {
        coEvery { client.get(any(), any()) } returns "[]"

        val result = service.listIssues("octocat", "empty-repo")

        assertEquals(0, result.size)
    }
}
