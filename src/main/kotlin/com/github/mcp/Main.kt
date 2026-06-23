package com.github.mcp

import com.github.mcp.config.ConfigLoader
import com.github.mcp.config.TransportMode
import com.github.mcp.github.client.KtorGitHubHttpClient
import com.github.mcp.github.service.GitHubIssueServiceImpl
import com.github.mcp.github.service.GitHubRepositoryServiceImpl
import com.github.mcp.mcp.handler.DefaultMcpProtocolHandler
import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.server.McpServer
import com.github.mcp.tool.issues.ListIssuesTool
import com.github.mcp.tool.repos.GetRepositoryTool
import com.github.mcp.tool.repos.ListRepositoriesTool
import com.github.mcp.transport.http.HttpTransport
import com.github.mcp.transport.stdio.StdioTransport
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("com.github.mcp.Main")

fun main() {
    log.info("GitHub MCP Server starting")

    val configLoader = ConfigLoader()
    val githubConfig = configLoader.loadGitHubConfig()
    val serverConfig = configLoader.loadServerConfig()

    val httpClient = HttpClient(CIO)
    val githubHttpClient = KtorGitHubHttpClient(githubConfig, httpClient)

    val repositoryService = GitHubRepositoryServiceImpl(githubHttpClient)
    val issueService = GitHubIssueServiceImpl(githubHttpClient)

    val registry = DefaultToolRegistry()
    registry.register(ListRepositoriesTool(repositoryService))
    registry.register(GetRepositoryTool(repositoryService))
    registry.register(ListIssuesTool(issueService))

    log.info("Registered {} tools: {}", registry.listTools().size, registry.listTools().map { it.name })
    log.info("Transport mode: {}", serverConfig.transportMode)

    val handler = DefaultMcpProtocolHandler(registry)

    runBlocking {
        when (serverConfig.transportMode) {
            TransportMode.STDIO -> {
                McpServer(StdioTransport(), handler, registry).start()
            }
            TransportMode.HTTP -> {
                val http = HttpTransport(handler, serverConfig.port)
                http.start()
                awaitCancellation()
            }
            TransportMode.HYBRID -> {
                val http = HttpTransport(handler, serverConfig.port)
                http.start()
                McpServer(StdioTransport(), handler, registry).start()
                http.stop()
            }
        }
    }

    httpClient.close()
    log.info("GitHub MCP Server stopped")
}
