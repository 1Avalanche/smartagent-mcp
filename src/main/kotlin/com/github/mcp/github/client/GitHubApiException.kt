package com.github.mcp.github.client

sealed class GitHubApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    class NotFound(resource: String) :
        GitHubApiException("GitHub resource not found: $resource")

    class Unauthorized :
        GitHubApiException("GitHub API unauthorized — check GITHUB_TOKEN")

    class RateLimited(val retryAfterSeconds: Int) :
        GitHubApiException("GitHub API rate limited, retry after $retryAfterSeconds s")

    class NetworkError(cause: Throwable) :
        GitHubApiException("GitHub API network error: ${cause.message}", cause)

    class ApiError(val statusCode: Int, val body: String) :
        GitHubApiException("GitHub API error $statusCode: $body")
}
