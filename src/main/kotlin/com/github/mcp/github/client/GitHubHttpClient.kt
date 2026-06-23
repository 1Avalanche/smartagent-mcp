package com.github.mcp.github.client

interface GitHubHttpClient {
    suspend fun get(path: String, params: Map<String, String> = emptyMap()): String
}
