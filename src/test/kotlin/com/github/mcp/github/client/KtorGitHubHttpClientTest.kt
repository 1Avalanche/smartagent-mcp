package com.github.mcp.github.client

import com.github.mcp.config.GitHubConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class KtorGitHubHttpClientTest {

    private val config = GitHubConfig(token = "ghp_test123")

    private fun client(engine: MockEngine) = KtorGitHubHttpClient(config, HttpClient(engine))

    @Test
    fun `get returns body on 200`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"name":"test-repo"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val result = client(engine).get("/repos/owner/test-repo")
        assertEquals("""{"name":"test-repo"}""", result)
    }

    @Test
    fun `get sends Authorization header with token`() = runTest {
        var capturedAuth: String? = null
        val engine = MockEngine { request ->
            capturedAuth = request.headers["Authorization"]
            respond("""{}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        client(engine).get("/test")
        assertEquals("Bearer ghp_test123", capturedAuth)
    }

    @Test
    fun `get sends GitHub API version header`() = runTest {
        var capturedVersion: String? = null
        val engine = MockEngine { request ->
            capturedVersion = request.headers["X-GitHub-Api-Version"]
            respond("""{}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        client(engine).get("/test")
        assertEquals("2022-11-28", capturedVersion)
    }

    @Test
    fun `get appends query params`() = runTest {
        var capturedUrl: String? = null
        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            respond("""{}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        client(engine).get("/search/repositories", mapOf("q" to "kotlin", "per_page" to "10"))
        assertNotNull(capturedUrl)
        assert(capturedUrl!!.contains("q=kotlin")) { "Expected q=kotlin in $capturedUrl" }
        assert(capturedUrl!!.contains("per_page=10")) { "Expected per_page=10 in $capturedUrl" }
    }

    @Test
    fun `get throws NotFound on 404`() = runTest {
        val engine = MockEngine { respond("Not Found", HttpStatusCode.NotFound) }
        var caught: GitHubApiException.NotFound? = null
        try {
            client(engine).get("/repos/missing/repo")
        } catch (e: GitHubApiException.NotFound) {
            caught = e
        }
        assertNotNull(caught)
    }

    @Test
    fun `get throws Unauthorized on 401`() = runTest {
        val engine = MockEngine { respond("Unauthorized", HttpStatusCode.Unauthorized) }
        var caught: GitHubApiException.Unauthorized? = null
        try {
            client(engine).get("/repos/owner/repo")
        } catch (e: GitHubApiException.Unauthorized) {
            caught = e
        }
        assertNotNull(caught)
    }

    @Test
    fun `get throws RateLimited on 403 with zero remaining`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"message":"API rate limit exceeded"}""",
                status = HttpStatusCode.Forbidden,
                headers = Headers.build {
                    append("X-RateLimit-Remaining", "0")
                    append("X-RateLimit-Reset", "${System.currentTimeMillis() / 1000 + 3600}")
                },
            )
        }
        var caught: GitHubApiException.RateLimited? = null
        try {
            client(engine).get("/test")
        } catch (e: GitHubApiException.RateLimited) {
            caught = e
        }
        assertNotNull(caught)
        assert(caught!!.retryAfterSeconds > 0) { "retryAfterSeconds should be > 0" }
    }

    @Test
    fun `get throws ApiError on 403 with remaining quota`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"message":"Forbidden"}""",
                status = HttpStatusCode.Forbidden,
                headers = Headers.build { append("X-RateLimit-Remaining", "50") },
            )
        }
        var caught: GitHubApiException.ApiError? = null
        try {
            client(engine).get("/test")
        } catch (e: GitHubApiException.ApiError) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(403, caught!!.statusCode)
    }

    @Test
    fun `get throws ApiError on 5xx`() = runTest {
        val engine = MockEngine { respond("Internal Server Error", HttpStatusCode.InternalServerError) }
        var caught: GitHubApiException? = null
        try {
            client(engine).get("/test")
        } catch (e: GitHubApiException) {
            caught = e
        }
        assertInstanceOf(GitHubApiException.ApiError::class.java, caught)
        assertEquals(500, (caught as GitHubApiException.ApiError).statusCode)
    }
}
