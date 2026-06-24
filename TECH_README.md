# Technical Reference

**Stack:** Kotlin 2.1.20 · Gradle 8.13 (Kotlin DSL) · JVM 21 · MCP spec `2024-11-05`  
**Key libs:** Ktor CIO 3.1.3 · kotlinx.serialization 1.8.1 · Kotlin Coroutines 1.10.1 · SQLite JDBC 3.47.1.0 · MockK 1.14.2 · JUnit 5

---

## Package map

```
com.github.mcp
├── config/              — typed config objects, env reading
├── github/
│   ├── client/          — GitHub HTTP client, exceptions
│   ├── model/           — GitHub API DTOs
│   └── service/         — composed GitHub operations
├── reminder/
│   ├── model/           — Reminder entity, ReminderStatus enum
│   ├── repository/      — ReminderRepository interface + SQLite impl
│   ├── service/         — ReminderService interface + impl
│   ├── notifier/        — ReminderNotifier interface, LoggingReminderNotifier
│   └── scheduler/       — ReminderScheduler (background coroutine)
├── telegram/            — TelegramClient, TelegramReminderNotifier, config, exceptions
├── tool/
│   ├── base/            — Tool interface, ToolResult, ToolInput, ToolParameter
│   ├── repos/           — ListRepositoriesTool, GetRepositoryTool
│   ├── issues/          — ListIssuesTool
│   └── reminders/       — CreateReminderTool, ListPendingRemindersTool, GetReminderSummaryTool
├── mcp/
│   ├── protocol/        — JSON-RPC 2.0 types, MCP models
│   ├── handler/         — request dispatch, ToolResult → McpResponse mapping
│   └── registry/        — tool registration and lookup
├── transport/
│   ├── base/            — Transport interface
│   ├── stdio/           — StdioTransport
│   └── http/            — HttpTransport (Ktor CIO)
├── server/              — McpServer (stdio message loop)
└── Main.kt              — DI wiring, transport selection, notifier fallback
```

---

## Classes

### `config/`

| Class | Role |
|-------|------|
| `ConfigLoader` | Reads all env vars, returns typed config objects |
| `GitHubConfig` | `token: String`, `baseUrl: String` |
| `ServerConfig` | `transportMode: TransportMode`, `port: Int` |
| `DatabaseConfig` | `dbPath: String` (default `reminders.db`) |

---

### `github/client/`

| Class | Role |
|-------|------|
| `GitHubHttpClient` | Interface — `suspend get(path, params): String` |
| `KtorGitHubHttpClient` | Ktor CIO; `Authorization: Bearer`; handles rate-limit / 404 / 401 |
| `GitHubApiException` | Sealed — `Unauthorized`, `NotFound`, `RateLimited(retryAfterSeconds)`, `ApiError`, `NetworkError` |

---

### `github/model/`

`@Serializable` data classes mirroring GitHub REST API.

| Class | Key fields |
|-------|-----------|
| `Repository` | `fullName`, `description`, `language`, `stargazersCount`, `forksCount`, `openIssuesCount`, `defaultBranch`, `private`, `htmlUrl` |
| `Owner` | `login` |
| `Issue` | `number`, `title`, `state`, `htmlUrl`, `updatedAt`, `labels: List<Label>` |
| `Label` | `name` |
| `SearchRepositoriesResult` | `totalCount`, `items: List<Repository>` |

---

### `github/service/`

| Class | Role |
|-------|------|
| `GitHubRepositoryService` | Interface — `suspend searchRepositories(query, perPage, page)`, `suspend getRepository(owner, repo)` |
| `GitHubRepositoryServiceImpl` | Calls `GitHubHttpClient`, deserializes into models |
| `GitHubIssueService` | Interface — `suspend listIssues(owner, repo, state, perPage)` |
| `GitHubIssueServiceImpl` | Calls `GitHubHttpClient`, deserializes into `List<Issue>` |

---

### `reminder/model/`

| Class | Role |
|-------|------|
| `Reminder` | Entity — `id: Long`, `chatId: Long`, `text: String`, `executeAt: Instant`, `status: ReminderStatus`, `createdAt: Instant` |
| `ReminderStatus` | Enum — `PENDING`, `SENT` |

---

### `reminder/repository/`

| Class | Role |
|-------|------|
| `ReminderRepository` | Interface — `save`, `findById`, `findDueReminders(now)`, `markSent`, `countPending`, `listPending` — all `suspend` |
| `SQLiteReminderRepository` | Raw JDBC; schema created on init; timestamps as epoch millis; single `Connection` + `Mutex` for coroutine safety; `withContext(Dispatchers.IO)` on all calls |

---

### `reminder/service/`

| Class | Role |
|-------|------|
| `ReminderService` | Interface — `createReminder(chatId, text, executeAt)`, `getPendingReminders()`, `getDueReminders(now)`, `markSent(id)` |
| `ReminderServiceImpl` | Delegates to `ReminderRepository`; stamps `createdAt = Instant.now()` and `id = 0L` on new records |

---

### `reminder/notifier/`

| Class | Role |
|-------|------|
| `ReminderNotifier` | Interface — `suspend send(chatId: Long, text: String)` |
| `LoggingReminderNotifier` | Fallback impl — logs via SLF4J: `[REMINDER] chatId={} text={}` |

---

### `reminder/scheduler/`

| Class | Role |
|-------|------|
| `ReminderScheduler` | `start(scope: CoroutineScope): Job` — launches background coroutine; polls every `intervalMillis` (default 60 000ms); outer `try-catch` survives `getDueReminders` failures; inner `try-catch` per reminder survives individual notifier failures; `CancellationException` always rethrown |

Failure model:
- `getDueReminders` throws → logged, tick skipped, loop continues
- `notifier.send` or `markSent` throws → that reminder skipped, stays `PENDING` for retry, next reminder still processed

---

### `telegram/`

| Class | Role |
|-------|------|
| `TelegramConfig` | `token: String`, `baseUrl` derived from token |
| `TelegramClient` | `suspend sendMessage(chatId, text)` — Ktor CIO POST to `sendMessage` endpoint; throws `TelegramApiException` on non-2xx or network error |
| `TelegramReminderNotifier` | Implements `ReminderNotifier`; delegates to `TelegramClient` |
| `TelegramApiException` | Typed exception for HTTP errors and network failures |

Notifier selection in `Main.kt`:
```
TELEGRAM_BOT_TOKEN set     → TelegramReminderNotifier
TELEGRAM_BOT_TOKEN missing → LoggingReminderNotifier (+ warn log)
```

---

### `tool/base/`

| Class | Role |
|-------|------|
| `Tool` | Interface — `name`, `description`, `parameters: List<ToolParameter>`, `suspend execute(ToolInput): ToolResult` |
| `ToolInput` | `data class` — `arguments: Map<String, String>` |
| `ToolParameter` | `data class` — `name`, `description`, `required: Boolean = true` |
| `ToolResult` | Sealed — `Success(content: String)` / `Error(message, code: ErrorCode)` |
| `ErrorCode` | Enum — `INTERNAL_ERROR`, `INVALID_PARAMS`, `NOT_FOUND`, `UNAUTHORIZED`, `RATE_LIMITED` |
| `ToolInputValidator` | Validates required parameters present in `ToolInput` |

---

### `tool/repos/`, `tool/issues/`, `tool/reminders/`

All implement `Tool`. No direct client calls — go through service layer.

| Class | Tool name | Parameters |
|-------|-----------|------------|
| `ListRepositoriesTool` | `list_repositories` | `query` (req), `per_page`, `page` |
| `GetRepositoryTool` | `get_repository` | `owner` (req), `repo` (req) |
| `ListIssuesTool` | `list_issues` | `owner` (req), `repo` (req), `state`, `per_page` |
| `CreateReminderTool` | `create_reminder` | `chat_id` (req), `text` (req), `execute_at_epoch_millis` (req) |
| `ListPendingRemindersTool` | `list_pending_reminders` | — |
| `GetReminderSummaryTool` | `get_reminder_summary` | — |

---

### `mcp/protocol/`

`@Serializable` types for JSON-RPC 2.0 and MCP protocol. No business logic.

| Class | Role |
|-------|------|
| `JsonRpcRequest` | `jsonrpc`, `method`, `params: JsonObject?`, `id: JsonElement?` |
| `JsonRpcResponse` | `jsonrpc`, `result: JsonElement?`, `error: JsonRpcError?`, `id: JsonElement?` |
| `JsonRpcError` | `code: Int`, `message: String` |
| `McpInitializeResult` | `protocolVersion`, `capabilities: McpCapabilities`, `serverInfo: McpServerInfo` |
| `McpCapabilities` | `tools: McpToolsCapability` — `@EncodeDefault` (MCP Inspector requires key present) |
| `McpToolsListResult` | `tools: List<McpToolDefinition>` |
| `McpToolDefinition` | `name`, `description`, `inputSchema: JsonObject` |
| `McpToolCallParams` | `name`, `arguments: JsonObject` |
| `McpToolCallResult` | `content: List<McpTextContent>`, `isError: Boolean` |
| `McpTextContent` | `type = "text"`, `text: String` |

---

### `mcp/handler/`

| Class | Role |
|-------|------|
| `McpProtocolHandler` | Interface — `suspend handle(JsonRpcRequest): JsonRpcResponse` |
| `DefaultMcpProtocolHandler` | Dispatches `initialize` / `tools/list` / `tools/call`; maps `ToolResult → McpToolCallResult` |
| `ToolParameterMapper` | `object` — converts `List<ToolParameter>` to JSON Schema `JsonObject` |
| `ToolSchemaBuilder` | Builds JSON Schema `type: object` with `properties` and `required` |

---

### `mcp/registry/`

| Class | Role |
|-------|------|
| `ToolRegistry` | Interface — `register(Tool)`, `find(name): Tool?`, `listTools(): List<Tool>` |
| `DefaultToolRegistry` | In-memory map implementation |

---

### `transport/`

| Class | Role |
|-------|------|
| `Transport` | Interface — `suspend readMessage(): String`, `suspend sendMessage(json: String)`, `suspend close()` |
| `StdioTransport` | Implements `Transport` via injectable `InputStream`/`OutputStream`; `Dispatchers.IO`; throws `EOFException` on stdin close |
| `HttpTransport` | **Not** a `Transport` implementor. Self-contained Ktor CIO server. Routes: `POST /mcp`, `GET /health`, `GET /mcp/stream` (SSE stub) |

---

### `server/`

| Class | Role |
|-------|------|
| `McpServer` | Stdio message loop: `readMessage()` → skip blank / notifications → parse → `handler.handle()` → `sendMessage()`. `-32700` on parse error. `EOFException` → clean shutdown |

---

### `Main.kt`

Wires all dependencies, selects notifier, starts scheduler, selects transport:

```
STDIO  → McpServer(StdioTransport(), handler, registry).start()
HTTP   → HttpTransport(handler, port).start() + awaitCancellation()
HYBRID → HttpTransport.start() + McpServer(StdioTransport()).start() + HttpTransport.stop()
```

Scheduler is started inside `runBlocking { scheduler.start(this) }` — cancelled automatically when the server shuts down.

---

## Full data flow

### MCP request (tools)

```
MCP Client
    │  JSON-RPC 2.0 (stdio line / HTTP POST)
    ▼
Transport (StdioTransport | HttpTransport)
    ▼
McpServer / HttpTransport route
    │  JsonRpcRequest
    ▼
DefaultMcpProtocolHandler
    │  tools/call → ToolRegistry.find(name) → Tool.execute(ToolInput)
    ▼
Tool
    │  GitHub tools → GitHubService → KtorGitHubHttpClient → GitHub REST API
    │  Reminder tools → ReminderService → SQLiteReminderRepository
    ▼  ToolResult.Success | ToolResult.Error
DefaultMcpProtocolHandler (maps to McpToolCallResult)
    │  JsonRpcResponse
    ▼
Transport → MCP Client
```

### Background reminder delivery

```
ReminderScheduler (every 60s)
    │  getDueReminders(now) → SQLiteReminderRepository
    ▼
ReminderNotifier.send(chatId, text)
    ├── TelegramReminderNotifier → TelegramClient → Telegram Bot API
    └── LoggingReminderNotifier → SLF4J → stderr
    ▼ (on success)
ReminderService.markSent(id) → SQLiteReminderRepository
```

---

## Layer rules

- `tool/*` never imports MCP types; `mcp/protocol` never imports `ToolResult`
- `reminder/*` never imports MCP types or tool types
- `telegram/*` never imports tool types or MCP types — delivery adapter only
- `github/client` never knows about MCP, tools, or reminders
- `scheduler` never knows about Telegram — depends only on `ReminderNotifier` interface
- All I/O is `suspend`; `runBlocking` only at `main()` entry point
- `stdout` is MCP protocol channel only — all logs go to `stderr` via Logback
