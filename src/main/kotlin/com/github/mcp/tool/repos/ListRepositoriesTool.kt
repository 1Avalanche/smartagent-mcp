package com.github.mcp.tool.repos

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.service.GitHubRepositoryService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import org.slf4j.LoggerFactory

class ListRepositoriesTool(
    private val repositoryService: GitHubRepositoryService,
) : Tool {

    private val log = LoggerFactory.getLogger(ListRepositoriesTool::class.java)

    override val name = "list_repositories"
    override val description = "Search GitHub repositories by query string"
    override val parameters = listOf(
        ToolParameter(name = "query", description = "Search query (GitHub search syntax supported)"),
        ToolParameter(name = "per_page", description = "Results per page, 1-100 (default: 30)", required = false),
        ToolParameter(name = "page", description = "Page number (default: 1)", required = false),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val query = input.arguments["query"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: query", ErrorCode.INVALID_PARAMS)

        val perPage = input.arguments["per_page"]?.toIntOrNull()?.coerceIn(1, 100) ?: 30
        val page = input.arguments["page"]?.toIntOrNull()?.coerceIn(1, Int.MAX_VALUE) ?: 1

        log.debug("Executing list_repositories: query={} perPage={} page={}", query, perPage, page)

        return try {
            val result = repositoryService.searchRepositories(query, perPage, page)
            val content = buildString {
                appendLine("Found ${result.totalCount} repositories (showing ${result.items.size}):")
                result.items.forEach { repo ->
                    appendLine("- ${repo.fullName}: ${repo.description ?: "no description"}")
                    appendLine("  Stars: ${repo.stargazersCount}, Forks: ${repo.forksCount}, Language: ${repo.language ?: "unknown"}")
                    appendLine("  ${repo.htmlUrl}")
                }
            }
            ToolResult.Success(content.trim())
        } catch (e: GitHubApiException.RateLimited) {
            ToolResult.Error("GitHub API rate limited, retry after ${e.retryAfterSeconds}s", ErrorCode.RATE_LIMITED)
        } catch (e: GitHubApiException) {
            ToolResult.Error("GitHub API error: ${e.message}", ErrorCode.INTERNAL_ERROR)
        }
    }
}
