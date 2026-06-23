package com.github.mcp.github.service

import com.github.mcp.github.model.Repository
import com.github.mcp.github.model.SearchRepositoriesResult

interface GitHubRepositoryService {
    suspend fun searchRepositories(query: String, perPage: Int = 30, page: Int = 1): SearchRepositoriesResult
    suspend fun getRepository(owner: String, repo: String): Repository
}
