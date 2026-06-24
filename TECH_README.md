# Technical Reference

**Stack:** Kotlin 2.1.20 · Gradle 8.13 (Kotlin DSL) · JVM 17 · MCP spec `2024-11-05`  
**Key libs:** Ktor CIO 3.1.3 · kotlinx.serialization 1.8.1 · Kotlin Coroutines 1.10.1 · MockK 1.14.2 · JUnit 5

---

## Package map

```
com.github.mcp
├── config/          — typed config, env reading
├── github/
│   ├── client/      — GitHub HTTP client, exceptions
│   ├── model/       — GitHub API DTOs
│   └── service/     — composed GitHub operations
├── tool/
│   ├── base/        — Tool interface, ToolResult, ToolInput, ToolParameter
│   ├── repos/       — ListRepositoriesTool, GetRepositoryTool
│   └── issues/      — ListIssuesTool
├── mcp/
│   ├── protocol/    — JSON-RPC 2.0 types, MCP models
│   ├── handler/     — request dispatch, ToolResult → McpResponse mapping
│   └── registry/    — tool registration and lookup
├── transport/
│   ├── base/        — Transport interface
│   ├── stdio/       — StdioTransport
│   └── http/        — HttpTransport (Ktor CIO)
├── server/          — McpServer (stdio message loop)
└── Main.kt          — DI wiring, transport selection
```

---

## Classes

### `config/`

| Class | Role |
|-------|------|
| `ConfigLoader` | Reads env vars (`GITHUB_TOKEN`, `MCP_TRANSPORT_MODE`, `MCP_HTTP_PORT`), returns typed config objects |
| `GitHubConfig` | `data class` — `token: String`, `baseUrl: String` |
| `ServerConfig` | `data class` — `transportMode: TransportMode`, `port: Int` |

---

### `github/client/`

| Class | Role |
|-------|------|
| `GitHubHttpClient` | Interface — `suspend get(path, params): String` |
| `KtorGitHubHttpClient` | Implements `GitHubHttpClient` via Ktor CIO; adds `Authorization: Bearer`, handles rate-limit / 404 / 401 |
| `GitHubApiException` | Sealed class — `Unauthorized`, `NotFound`, `RateLimited(retryAfterSeconds)`, `HttpError(status, body)` |

---

### `github/model/`

Pure `@Serializable` data classes mirroring GitHub REST API responses.

| Class | Fields |
|-------|--------|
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

### `tool/base/`

| Class | Role |
|-------|------|
| `Tool` | Interface — `name`, `description`, `parameters: List<ToolParameter>`, `suspend execute(ToolInput): ToolResult` |
| `ToolInput` | `data class` — `arguments: Map<String, String>` |
| `ToolParameter` | `data class` — `name`, `description`, `required: Boolean = true` |
| `ToolResult` | Sealed — `Success(content: String)` / `Error(message, code: ErrorCode)` |
| `ErrorCode` | Enum — `INTERNAL_ERROR`, `INVALID_PARAMS`, `NOT_FOUND`, `UNAUTHORIZED`, `RATE_LIMITED` |
| `ToolInputValidator` | Validates required parameters are present in `ToolInput` |

---

### `tool/repos/` and `tool/issues/`

All implement `Tool`. No direct GitHub client calls — go through service layer.

| Class | Tool name | Parameters |
|-------|-----------|------------|
| `ListRepositoriesTool` | `list_repositories` | `query` (req), `per_page`, `page` |
| `GetRepositoryTool` | `get_repository` | `owner` (req), `repo` (req) |
| `ListIssuesTool` | `list_issues` | `owner` (req), `repo` (req), `state`, `per_page` |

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
| `ToolParameterMapper` | `object` — converts `List<ToolParameter>` to JSON Schema `JsonObject` for `McpToolDefinition.inputSchema` |
| `ToolSchemaBuilder` | Builds JSON Schema object structure (`type: object`, `properties`, `required`) |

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
| `HttpTransport` | **Not** a `Transport` implementor. Self-contained Ktor CIO server with `start()` / `stop()`. Routes: `POST /mcp`, `GET /health`, `GET /mcp/stream` (SSE stub) |

---

### `server/`

| Class | Role |
|-------|------|
| `McpServer` | Stdio message loop: `readMessage()` → skip blank / notifications → parse → `handler.handle()` → `sendMessage()`. `-32700` on parse error. `EOFException` → clean shutdown |

---

### `Main.kt`

Wires all dependencies, selects transport from `ServerConfig.transportMode`:

```
STDIO  → McpServer(StdioTransport(), handler, registry).start()
HTTP   → HttpTransport(handler, port).start() + awaitCancellation()
HYBRID → HttpTransport.start() + McpServer(StdioTransport()).start() + HttpTransport.stop()
```

---

## Data flow

```
MCP Client
    │  JSON-RPC 2.0 (stdio line / HTTP POST)
    ▼
Transport (StdioTransport | HttpTransport)
    │
    ▼
McpServer / HttpTransport route
    │  JsonRpcRequest
    ▼
DefaultMcpProtocolHandler
    │  tools/call → ToolRegistry.find(name) → Tool.execute(ToolInput)
    ▼
Tool (ListRepositoriesTool | GetRepositoryTool | ListIssuesTool)
    │  via GitHubRepositoryService | GitHubIssueService
    ▼
KtorGitHubHttpClient → GitHub REST API
    │
    ▼  ToolResult.Success | ToolResult.Error
DefaultMcpProtocolHandler (maps to McpToolCallResult)
    │  JsonRpcResponse
    ▼
Transport → MCP Client
```

---

## Layer rules (short)

- `tool/*` never imports MCP types; `mcp/protocol` never imports `ToolResult`
- `github/client` never knows about MCP or tools
- `Main.kt` ≤ 30 lines: wiring only
- All I/O is `suspend`; `runBlocking` only at `main()` entry point
- `stdout` is MCP protocol channel only — all logs go to `stderr` via Logback
