package com.github.mcp.config

class ConfigLoader {

    fun loadGitHubConfig(): GitHubConfig = GitHubConfig(
        token = System.getenv("GITHUB_TOKEN").orEmpty(),
    )

    fun loadServerConfig(): ServerConfig = ServerConfig(
        transportMode = (System.getenv("MCP_TRANSPORT_MODE") ?: System.getenv("TRANSPORT_MODE"))
            ?.let { runCatching { TransportMode.valueOf(it.uppercase()) }.getOrNull() }
            ?: TransportMode.STDIO,
        port = System.getenv("MCP_HTTP_PORT")?.toIntOrNull()
            ?: System.getenv("PORT")?.toIntOrNull()
            ?: 8080,
    )
}
