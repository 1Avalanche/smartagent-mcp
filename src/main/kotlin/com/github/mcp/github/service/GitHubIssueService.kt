package com.github.mcp.github.service

import com.github.mcp.github.model.Issue

interface GitHubIssueService {
    suspend fun listIssues(owner: String, repo: String, state: String = "open", perPage: Int = 30): List<Issue>
    suspend fun getIssue(owner: String, repo: String, number: Int): Issue
}
