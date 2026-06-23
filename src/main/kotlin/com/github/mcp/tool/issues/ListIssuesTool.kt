package com.github.mcp.tool.issues

import com.github.mcp.github.client.GitHubApiException
import com.github.mcp.github.service.GitHubIssueService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import org.slf4j.LoggerFactory

class ListIssuesTool(
    private val issueService: GitHubIssueService,
) : Tool {

    private val log = LoggerFactory.getLogger(ListIssuesTool::class.java)

    override val name = "list_issues"
    override val description = "List issues for a GitHub repository"
    override val parameters = listOf(
        ToolParameter(name = "owner", description = "Repository owner (username or organization)"),
        ToolParameter(name = "repo", description = "Repository name"),
        ToolParameter(name = "state", description = "Issue state: open, closed, or all (default: open)", required = false),
        ToolParameter(name = "per_page", description = "Results per page, 1-100 (default: 30)", required = false),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val owner = input.arguments["owner"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: owner", ErrorCode.INVALID_PARAMS)
        val repo = input.arguments["repo"]?.takeIf { it.isNotBlank() }
            ?: return ToolResult.Error("Missing required argument: repo", ErrorCode.INVALID_PARAMS)

        val state = input.arguments["state"]?.lowercase() ?: "open"
        if (state !in VALID_STATES) {
            return ToolResult.Error(
                "Invalid state '$state'. Must be one of: ${VALID_STATES.joinToString(", ")}",
                ErrorCode.INVALID_PARAMS,
            )
        }

        val perPage = input.arguments["per_page"]?.toIntOrNull()?.coerceIn(1, 100) ?: 30

        log.debug("Executing list_issues: {}/{} state={} perPage={}", owner, repo, state, perPage)

        return try {
            val issues = issueService.listIssues(owner, repo, state, perPage)
            if (issues.isEmpty()) {
                return ToolResult.Success("No $state issues found in $owner/$repo")
            }
            val content = buildString {
                appendLine("$state issues in $owner/$repo (${issues.size} shown):")
                issues.forEach { issue ->
                    appendLine("#${issue.number}: ${issue.title}")
                    appendLine("  State: ${issue.state} | Updated: ${issue.updatedAt}")
                    if (issue.labels.isNotEmpty()) {
                        appendLine("  Labels: ${issue.labels.joinToString(", ") { it.name }}")
                    }
                    appendLine("  ${issue.htmlUrl}")
                }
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

    companion object {
        private val VALID_STATES = setOf("open", "closed", "all")
    }
}
