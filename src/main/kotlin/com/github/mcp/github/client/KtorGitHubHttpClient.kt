package com.github.mcp.github.client

import com.github.mcp.config.GitHubConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import org.slf4j.LoggerFactory

class KtorGitHubHttpClient(
    private val config: GitHubConfig,
    private val httpClient: HttpClient,
) : GitHubHttpClient {

    private val log = LoggerFactory.getLogger(KtorGitHubHttpClient::class.java)

    override suspend fun get(path: String, params: Map<String, String>): String {
        val url = "${config.baseUrl}$path"
        log.debug("GET {}", url)

        return try {
            val response = httpClient.get(url) {
                header("Authorization", "Bearer ${config.token}")
                header("Accept", "application/vnd.github.v3+json")
                header("X-GitHub-Api-Version", "2022-11-28")
                params.forEach { (key, value) -> parameter(key, value) }
            }

            when (response.status) {
                HttpStatusCode.OK -> response.bodyAsText()
                HttpStatusCode.NotFound -> throw GitHubApiException.NotFound(path)
                HttpStatusCode.Unauthorized -> throw GitHubApiException.Unauthorized()
                HttpStatusCode.Forbidden -> {
                    val remaining = response.headers["X-RateLimit-Remaining"]?.toIntOrNull() ?: 1
                    if (remaining == 0) {
                        val resetAt = response.headers["X-RateLimit-Reset"]?.toLongOrNull() ?: 0L
                        val retryAfter = maxOf(0L, resetAt - System.currentTimeMillis() / 1000).toInt()
                        throw GitHubApiException.RateLimited(retryAfter)
                    }
                    throw GitHubApiException.ApiError(403, response.bodyAsText())
                }
                else -> {
                    val body = response.bodyAsText()
                    if (response.status.isSuccess()) body
                    else throw GitHubApiException.ApiError(response.status.value, body)
                }
            }
        } catch (e: GitHubApiException) {
            throw e
        } catch (e: Exception) {
            throw GitHubApiException.NetworkError(e)
        }
    }
}
