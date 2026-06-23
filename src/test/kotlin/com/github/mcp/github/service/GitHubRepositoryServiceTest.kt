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

class GitHubRepositoryServiceTest {

    private val client = mockk<GitHubHttpClient>()
    private lateinit var service: GitHubRepositoryServiceImpl

    @BeforeEach
    fun setUp() {
        service = GitHubRepositoryServiceImpl(client)
    }

    // language=JSON
    private val repoJson = """
        {
            "id": 1296269,
            "name": "Hello-World",
            "full_name": "octocat/Hello-World",
            "owner": { "login": "octocat", "id": 1, "avatar_url": "https://avatars.githubusercontent.com/u/1", "type": "User" },
            "private": false,
            "fork": false,
            "html_url": "https://github.com/octocat/Hello-World",
            "stargazers_count": 80,
            "forks_count": 9,
            "open_issues_count": 0,
            "default_branch": "main"
        }
    """.trimIndent()

    // language=JSON
    private val searchJson = """
        {
            "total_count": 1,
            "incomplete_results": false,
            "items": [$repoJson]
        }
    """.trimIndent()

    @Test
    fun `searchRepositories deserializes response`() = runTest {
        coEvery { client.get(eq("/search/repositories"), any()) } returns searchJson

        val result = service.searchRepositories("Hello-World")

        assertEquals(1, result.totalCount)
        assertEquals(false, result.incompleteResults)
        assertEquals("Hello-World", result.items[0].name)
        assertEquals("octocat", result.items[0].owner.login)
    }

    @Test
    fun `searchRepositories passes query params to client`() = runTest {
        coEvery { client.get(any(), any()) } returns searchJson

        service.searchRepositories(query = "kotlin", perPage = 10, page = 2)

        coVerify {
            client.get(
                eq("/search/repositories"),
                match { it["q"] == "kotlin" && it["per_page"] == "10" && it["page"] == "2" },
            )
        }
    }

    @Test
    fun `getRepository deserializes response`() = runTest {
        coEvery { client.get(eq("/repos/octocat/Hello-World"), any()) } returns repoJson

        val result = service.getRepository("octocat", "Hello-World")

        assertEquals("Hello-World", result.name)
        assertEquals("octocat/Hello-World", result.fullName)
        assertEquals(80, result.stargazersCount)
    }

    @Test
    fun `getRepository propagates NotFound from client`() = runTest {
        coEvery { client.get(any(), any()) } throws GitHubApiException.NotFound("/repos/x/y")

        var caught: GitHubApiException.NotFound? = null
        try {
            service.getRepository("x", "y")
        } catch (e: GitHubApiException.NotFound) {
            caught = e
        }
        assertNotNull(caught)
    }

    @Test
    fun `searchRepositories propagates RateLimited from client`() = runTest {
        coEvery { client.get(any(), any()) } throws GitHubApiException.RateLimited(60)

        var caught: GitHubApiException.RateLimited? = null
        try {
            service.searchRepositories("kotlin")
        } catch (e: GitHubApiException.RateLimited) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(60, caught!!.retryAfterSeconds)
    }

    @Test
    fun `getRepository ignores unknown JSON fields`() = runTest {
        val jsonWithExtraFields = repoJson.replace(
            """"default_branch": "main"""",
            """"default_branch": "main", "unknown_field": "ignored", "another": 42""",
        )
        coEvery { client.get(any(), any()) } returns jsonWithExtraFields

        val result = service.getRepository("octocat", "Hello-World")
        assertEquals("Hello-World", result.name)
    }
}
