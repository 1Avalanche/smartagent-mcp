package com.github.mcp.tool.repos

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.service.GitHubRepositoryService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import org.slf4j.LoggerFactory

class GetRepositoryTool(
    private val repositoryService: GitHubRepositoryService,
) : Tool {

    private val log = LoggerFactory.getLogger(GetRepositoryTool::class.java)

    override val name = "get_repository"
    override val description = "Get details of a specific GitHub repository"
    override val parameters = listOf(
        ToolParameter(name = "owner", description = "Repository owner (username or organization)"),
        ToolParameter(name = "repo", description = "Repository name"),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val owner = input.arguments["owner"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: owner", ErrorCode.INVALID_PARAMS)
        val repo = input.arguments["repo"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: repo", ErrorCode.INVALID_PARAMS)

        log.debug("Executing get_repository: {}/{}", owner, repo)

        return try {
            val repository = repositoryService.getRepository(owner, repo)
            val content = buildString {
                appendLine(repository.fullName)
                appendLine("Description: ${repository.description ?: "none"}")
                appendLine("Language: ${repository.language ?: "unknown"}")
                appendLine("Stars: ${repository.stargazersCount}")
                appendLine("Forks: ${repository.forksCount}")
                appendLine("Open issues: ${repository.openIssuesCount}")
                appendLine("Default branch: ${repository.defaultBranch}")
                appendLine("Private: ${repository.private}")
                appendLine("URL: ${repository.htmlUrl}")
            }
            ToolResult.Success(content.trim())
        } catch (e: GitHubApiException.NotFound) {
            ToolResult.Error("Repository $owner/$repo not found", ErrorCode.NOT_FOUND)
        } catch (e: GitHubApiException.RateLimited) {
            ToolResult.Error("GitHub API rate limited, retry after ${e.retryAfterSeconds}s", ErrorCode.RATE_LIMITED)
        } catch (e: GitHubApiException) {
            ToolResult.Error("GitHub API error: ${e.message}", ErrorCode.INTERNAL_ERROR)
        }
    }
}
