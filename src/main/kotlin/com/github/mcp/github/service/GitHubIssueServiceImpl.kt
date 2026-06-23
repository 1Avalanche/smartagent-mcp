package com.github.mcp.github.service

import com.github.mcp.github.client.GitHubHttpClient
import com.github.mcp.github.model.Issue
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class GitHubIssueServiceImpl(
    private val client: GitHubHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : GitHubIssueService {

    private val log = LoggerFactory.getLogger(GitHubIssueServiceImpl::class.java)

    override suspend fun listIssues(owner: String, repo: String, state: String, perPage: Int): List<Issue> {
        log.debug("listIssues {}/{} state={}", owner, repo, state)
        val body = client.get(
            path = "/repos/$owner/$repo/issues",
            params = mapOf("state" to state, "per_page" to perPage.toString()),
        )
        return json.decodeFromString(body)
    }

    override suspend fun getIssue(owner: String, repo: String, number: Int): Issue {
        log.debug("getIssue {}/{} #{}", owner, repo, number)
        val body = client.get("/repos/$owner/$repo/issues/$number")
        return json.decodeFromString(body)
    }
}
