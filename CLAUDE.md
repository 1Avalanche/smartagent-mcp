# GitHub MCP Server — Project Rules

You are working as a SOFTWARE ARCHITECT, not a DevOps engineer.
Your responsibility is code and architecture only.

## SYSTEM CONSTRAINTS:
1. Never install system-wide dependencies (brew, apt, yum, snap).
2. Never modify global environment.
3. Never assume missing tools should be installed automatically.
4. Always prefer project-local tooling:
    - Gradle Wrapper (./gradlew)
    - npm local scripts
    - docker if needed
5. If a tool is missing — report it, do NOT install it.
6. If external system changes are required, stop and ask for confirmation instead of executing.

## Project Identity

```
Group:    com.github.mcp
Artifact: github-mcp-server
Language: Kotlin 2.1.20
Build:    Gradle 8.13 (Kotlin DSL)
JVM:      17 (upgrade to 21 deferred to Docker base image in Stage 7)
MCP Spec: 2024-11-05
```

---

## Package Responsibilities

| Package | Owns | Must NOT |
|---|---|---|
| `config` | Env/file config, typed config objects | Touch GitHub API or MCP protocol |
| `github/client` | HTTP to GitHub, Bearer auth, retry, rate-limit | Know about MCP or tools |
| `github/model` | GitHub API DTOs | Contain business logic |
| `github/service` | Compose GitHub client calls into operations | Know about MCP protocol |
| `tool/base` | `Tool` interface, `ToolInput`, `ToolResult`, `ToolParameter` | Implement specific tools |
| `tool/{feature}` | Implement specific `Tool` instances | Call GitHub client directly — go through service |
| `mcp/protocol` | JSON-RPC 2.0 types, MCP types, serialization | Dispatch logic |
| `mcp/handler` | Dispatch requests, map `ToolResult` → `McpResponse` | Know transport internals |
| `mcp/registry` | Register and lookup tools by name | Call transport |
| `transport/base` | `Transport` interface: `suspend readMessage()`, `suspend sendMessage()` | Know MCP protocol |
| `transport/stdio` | Stdin/stdout I/O via injectable streams | Know about tools |
| `transport/http` | Ktor CIO server, SSE, health endpoint | Know about tools or MCP logic |
| `server` | Stdio message loop: read → deserialize → handle → serialize → send | Business logic |
| `Main.kt` | Select transport via config, wire dependencies, `server.start()` — max 30 lines | Anything else |

---

## Model Separation: ToolResult vs MCP Protocol

Two distinct layers with explicit mapping between them. Never bleed across boundary.

```
tool/base/ToolResult      — internal sealed class
  ToolResult.Success(content: String)
  ToolResult.Error(message: String, code: ErrorCode)

mcp/protocol/McpToolCallResult  — JSON-RPC 2.0 protocol type
  content: [{ type: "text", text: String }]
  isError: Boolean
```

`DefaultMcpProtocolHandler` (in `mcp/handler`) owns the mapping: `ToolResult → McpToolCallResult`.
No `ToolResult` type imported in `mcp/protocol`. No MCP types imported in `tool/`.

---

## Transport Architecture

Two distinct transport modes — not interchangeable.

### StdioTransport + McpServer (STDIO mode)
- `Transport` interface: `suspend readMessage() / sendMessage() / close()`
- `StdioTransport`: wraps injectable `InputStream`/`OutputStream`; uses `Dispatchers.IO`; throws `EOFException` on stdin close
- `McpServer`: reads line loop → skip blank → skip notifications (null id) → parse → handle → write; `-32700` on parse error; `CancellationException` rethrown; other exceptions logged, loop continues

### HttpTransport (HTTP / HYBRID mode)
- Does **NOT** implement `Transport` interface — HTTP is request/response, not a read/write stream
- Self-contained Ktor CIO server started via `start()` / stopped via `stop()`
- `internal fun Application.configureMcpRoutes(handler, json)` — exposed for `testApplication` in tests
- Endpoints:
  - `POST /mcp` — parse body → `McpProtocolHandler` → serialize response; `-32700` parse error, `-32603` handler exception
  - `GET /health` — `{"status":"ok"}`
  - `GET /mcp/stream` — SSE: sends `{"type":"connected"}` status event; full bidirectional streaming deferred

### Transport selection in Main.kt
```
STDIO  → McpServer(StdioTransport(), handler, registry).start()
HTTP   → HttpTransport(handler, port).start() + awaitCancellation()
HYBRID → HttpTransport.start() + McpServer(StdioTransport()).start() + HttpTransport.stop()
```

---

## Execution Model (suspend)

All I/O-touching functions are `suspend`. No blocking calls in coroutine context.

- `Transport.readMessage(): suspend String`
- `Transport.sendMessage(json: String): suspend Unit`
- `Tool.execute(input: ToolInput): suspend ToolResult`
- `GitHubService.*(): suspend T`
- `GitHubHttpClient.get(): suspend String` — Ktor CIO native

`runBlocking` used only at `Main.kt` top level to bridge to `main()`.
No raw `Thread`, no `runBlocking` inside business logic.

---

## Serialization Rules (kotlinx.serialization 1.8.1)

**Critical:** `encodeDefaults = false` is the default since kotlinx.serialization 1.5+.
Fields with default values are **not serialized** when equal to their default.

Rule: Any field that must always appear in JSON output (protocol-required) needs `@EncodeDefault`.

Current usages:
- `JsonRpcRequest.jsonrpc = "2.0"` → `@EncodeDefault`
- `JsonRpcResponse.jsonrpc = "2.0"` → `@EncodeDefault`
- `McpCapabilities.tools = McpToolsCapability()` → `@EncodeDefault` (MCP Inspector requires `tools` key present)

All `@EncodeDefault` usages require `@OptIn(ExperimentalSerializationApi::class)`.

`Json` instances used throughout: `Json { ignoreUnknownKeys = true }`. Do not set `encodeDefaults = true` globally — use `@EncodeDefault` at field level.

---

## Architecture Rules

1. **Single Responsibility** — one class, one job. Class name must describe that one job.
2. **No god classes** — class > ~200 lines: split it.
3. **No dump packages** — `util/` or `common/` forbidden. Name by domain.
4. **Composition over inheritance** — implement interfaces, not abstract base chains.
5. **Constructor injection only** — no field injection, no service locator, no `getInstance()`.
6. **No static mutable state** — no companion `val` holding mutable maps, no stateful `object`.
7. **GitHub models ≠ MCP models** — map explicitly at handler boundary. Never expose GitHub DTOs in protocol layer.
8. **ToolResult ≠ McpResponse** — internal result sealed class maps to protocol type in `mcp/handler`. No leaking either direction.
9. **Errors as values** — `ToolResult.Error` for tool failures. No throwing exceptions across layer boundaries.
10. **No blocking I/O in coroutines** — all async via `suspend`. No `Thread.sleep`, no `runBlocking` in services.
11. **Config is typed** — no `System.getenv("X")` in business code. Config layer owns env reading.
12. **Auth never logged** — `GITHUB_TOKEN` never appears in logs or error messages.
13. **`Main.kt` ≤ 30 lines** — wire DI, select transport, call `server.start()`. Nothing else.

---

## Testing Rules

14. **Mirror structure** — `src/test/.../github/service/RepoServiceTest.kt` mirrors `src/main/.../github/service/RepoService.kt`.
15. **Unit ≠ integration** — unit tests mock all external I/O. Integration tests in separate `integrationTest/` source set, not run in default CI pass.
16. **MockEngine for HTTP client** — `GitHubHttpClient` never makes real HTTP in unit tests. Use Ktor `MockEngine`.
17. **testApplication for HTTP server** — `HttpTransport` tested via Ktor `testApplication` + `configureMcpRoutes()`.
18. **MockK for mocking** — Kotlin-native, handles `suspend` functions. No Mockito.
19. **Test behavior, not internals** — assert what function returns, not how many times internal method was called (unless call count is the behavior under test).
20. **No `println` in tests** — use assertions. No print-and-eyeball verification.
21. **JUnit5** — parameterized tests, nested test classes, `@BeforeEach`/`@AfterEach`.

---

## Code Style Rules

22. **No comments explaining what** — code explains what. Comment only non-obvious WHY.
23. **Logging via SLF4J only** — `private val log = LoggerFactory.getLogger(this::class.java)`. No `println` in production code.
24. **stdout = MCP protocol channel only** — logback.xml writes exclusively to `System.err`. Critical invariant for stdio transport.
25. **No hardcoded strings** — tokens, base URLs, timeouts → config layer.
26. **Sealed classes for variants** — `ToolResult`, `GitHubApiException`, `ErrorCode` all sealed or enum.
27. **Explicit mapping functions** — no implicit casting between layers.

---

## Environment Variables

| Variable | Fallback | Default | Purpose |
|---|---|---|---|
| `GITHUB_TOKEN` | — | `""` | GitHub auth token |
| `MCP_TRANSPORT_MODE` | `TRANSPORT_MODE` | `STDIO` | Transport: `STDIO` / `HTTP` / `HYBRID` |
| `MCP_HTTP_PORT` | `PORT` | `8080` | HTTP server port |

---

## Libraries (pinned versions)

| Library | Version | Why |
|---|---|---|
| Kotlin | 2.1.20 | Language |
| Kotlin Coroutines | 1.10.1 | Async I/O |
| kotlinx.serialization | 1.8.1 | Compile-time JSON |
| Ktor Client (CIO) | 3.1.3 | GitHub API HTTP, testable via MockEngine |
| Ktor Server (CIO) | 3.1.3 | HTTP/SSE transport |
| Ktor Server SSE | 3.1.3 | SSE endpoint |
| Ktor Server Test Host | 3.1.3 | HTTP route testing |
| Koin | 4.0.2 | DI (declared, wiring manual in Main.kt) |
| JUnit5 | 5.12.2 | Test runner |
| MockK | 1.14.2 | Kotlin-native mocking, handles suspend |
| Logback + SLF4J | 1.5.18 / 2.0.17 | Logging to stderr |
| clikt | 5.0.3 | CLI arg parsing (declared, not yet used) |

Not using Spring. Not using Jackson. Not using Mockito.

---

## Stage Plan

| Stage | Goal | Status |
|---|---|---|
| 0 | Design & project rules | ✅ Done |
| 1 | Project skeleton | ✅ Done — Gradle, packages, interfaces, empty impls |
| 2 | GitHub API layer | ✅ Done — KtorGitHubHttpClient, models, services, MockEngine tests |
| 3 | Tool abstraction + implementations | ✅ Done — Tool interface, 3 tools (list_repositories, get_repository, list_issues), ToolRegistry |
| 4 | MCP protocol layer | ✅ Done — JSON-RPC 2.0, McpProtocolHandler, initialize/tools/list/tools/call |
| 5 | Transport layer (stdio) | ✅ Done — StdioTransport (injectable streams), McpServer loop |
| 6 | HTTP + SSE transport | ✅ Done — HttpTransport (Ktor), /mcp /health /mcp/stream, HYBRID mode, Docker |
| 7 | Production | ⏳ Pending — JVM 21, full SSE streaming, VPS deploy, health monitoring |

---

## Key Decisions (locked)

- MCP spec: `2024-11-05`
- Transport default: `STDIO` (MCP clients expect stdio)
- JSON-RPC: strictly 2.0 — `jsonrpc: "2.0"` always present via `@EncodeDefault`
- GitHub auth: `GITHUB_TOKEN` env var via `ConfigLoader` — never hardcoded, never logged
- `McpCapabilities.tools` must always serialize (use `@EncodeDefault`) — MCP Inspector requires key present
- `HttpTransport` is NOT a `Transport` implementor — HTTP lifecycle differs from stdio stream model
- SSE streaming: stub only (sends `connected` event); full session-correlated streaming is Stage 7
- `ToolParameterMapper` is an `object` in `mcp/handler` — schema conversion belongs to MCP layer, not tool layer
- No SupervisorJob yet — deferred to Stage 7 when concurrent request handling is needed
