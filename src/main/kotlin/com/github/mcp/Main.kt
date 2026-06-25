package com.github.mcp

import com.github.mcp.config.ConfigLoader
import com.github.mcp.config.TransportMode
import com.github.mcp.github.client.KtorGitHubHttpClient
import com.github.mcp.github.service.GitHubIssueServiceImpl
import com.github.mcp.github.service.GitHubRepositoryServiceImpl
import com.github.mcp.mcp.handler.DefaultMcpProtocolHandler
import com.github.mcp.mcp.registry.DefaultToolRegistry
import com.github.mcp.server.McpServer
import com.github.mcp.reminder.notifier.LoggingReminderNotifier
import com.github.mcp.reminder.notifier.ReminderNotifier
import com.github.mcp.reminder.repository.SQLiteReminderRepository
import com.github.mcp.reminder.scheduler.ReminderScheduler
import com.github.mcp.reminder.service.ReminderServiceImpl
import com.github.mcp.telegram.TelegramClient
import com.github.mcp.telegram.TelegramReminderNotifier
import com.github.mcp.tool.issues.ListIssuesTool
import com.github.mcp.tool.reminders.CreateReminderTool
import com.github.mcp.tool.reminders.DebugReminderTool
import com.github.mcp.tool.reminders.DebugRemindersTool
import com.github.mcp.tool.reminders.GetReminderSummaryTool
import com.github.mcp.tool.reminders.ListPendingRemindersTool
import com.github.mcp.tool.repos.GetRepositoryTool
import com.github.mcp.tool.repos.ListRepositoriesTool
import com.github.mcp.document.repository.SQLiteDocumentRepository
import com.github.mcp.document.service.DocumentServiceImpl
import com.github.mcp.tool.web.ExtractTextTool
import com.github.mcp.tool.web.FetchUrlTool
import com.github.mcp.tool.web.DeleteSavedDocumentTool
import com.github.mcp.tool.web.GetSavedDocumentTool
import com.github.mcp.tool.web.ListSavedDocumentsTool
import com.github.mcp.tool.web.SaveDocumentTool
import com.github.mcp.transport.http.HttpTransport
import com.github.mcp.transport.stdio.StdioTransport
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpRedirect
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("com.github.mcp.Main")

fun main() {
    log.info("GitHub MCP Server starting")

    val configLoader = ConfigLoader()
    val githubConfig = configLoader.loadGitHubConfig()
    val serverConfig = configLoader.loadServerConfig()
    val databaseConfig = configLoader.loadDatabaseConfig()

    val httpClient = HttpClient(CIO)
    val webHttpClient = HttpClient(CIO) { install(HttpRedirect) }
    val githubHttpClient = KtorGitHubHttpClient(githubConfig, httpClient)

    val repositoryService = GitHubRepositoryServiceImpl(githubHttpClient)
    val issueService = GitHubIssueServiceImpl(githubHttpClient)

    val reminderRepository = SQLiteReminderRepository(databaseConfig.dbPath)
    val documentRepository = SQLiteDocumentRepository(databaseConfig.dbPath)
    val documentService = DocumentServiceImpl(documentRepository)
    val reminderService = ReminderServiceImpl(reminderRepository)

    val registry = DefaultToolRegistry()
    registry.register(ListRepositoriesTool(repositoryService))
    registry.register(GetRepositoryTool(repositoryService))
    registry.register(ListIssuesTool(issueService))
    registry.register(CreateReminderTool(reminderService))
    registry.register(ListPendingRemindersTool(reminderService))
    registry.register(GetReminderSummaryTool(reminderService))
    registry.register(DebugRemindersTool(reminderService))
    registry.register(DebugReminderTool(reminderService))
    registry.register(FetchUrlTool(webHttpClient))
    registry.register(ExtractTextTool())
    registry.register(SaveDocumentTool(documentService))
    registry.register(ListSavedDocumentsTool(documentService))
    registry.register(GetSavedDocumentTool(documentService))
    registry.register(DeleteSavedDocumentTool(documentService))

    log.info("Registered {} tools: {}", registry.listTools().size, registry.listTools().map { it.name })
    log.info("Transport mode: {}", serverConfig.transportMode)

    val handler = DefaultMcpProtocolHandler(registry)

    val telegramConfig = configLoader.loadTelegramConfig()
    val notifier: ReminderNotifier = if (telegramConfig.token.isNotBlank()) {
        log.info("Telegram notifier active")
        TelegramReminderNotifier(TelegramClient(telegramConfig, httpClient))
    } else {
        log.warn("TELEGRAM_BOT_TOKEN not set — falling back to LoggingReminderNotifier")
        LoggingReminderNotifier()
    }
    val scheduler = ReminderScheduler(reminderService, notifier)

    runBlocking {
        scheduler.start(this)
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
    webHttpClient.close()
    log.info("GitHub MCP Server stopped")
}
