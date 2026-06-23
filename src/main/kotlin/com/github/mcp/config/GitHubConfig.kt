package com.github.mcp.config

data class GitHubConfig(
    val token: String,
    val baseUrl: String = "https://api.github.com",
)
