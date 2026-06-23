package com.github.mcp.github.service

import com.github.mcp.github.client.GitHubHttpClient
import com.github.mcp.github.model.Repository
import com.github.mcp.github.model.SearchRepositoriesResult
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class GitHubRepositoryServiceImpl(
    private val client: GitHubHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : GitHubRepositoryService {

    private val log = LoggerFactory.getLogger(GitHubRepositoryServiceImpl::class.java)

    override suspend fun searchRepositories(query: String, perPage: Int, page: Int): SearchRepositoriesResult {
        log.debug("searchRepositories query={} page={}", query, page)
        val body = client.get(
            path = "/search/repositories",
            params = mapOf("q" to query, "per_page" to perPage.toString(), "page" to page.toString()),
        )
        return json.decodeFromString(body)
    }

    override suspend fun getRepository(owner: String, repo: String): Repository {
        log.debug("getRepository {}/{}", owner, repo)
        val body = client.get("/repos/$owner/$repo")
        return json.decodeFromString(body)
    }
}
