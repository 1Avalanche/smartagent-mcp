# GitHub MCP Server

MCP server that exposes GitHub API as tools for AI assistants (Claude, Cursor, etc.).

Connect any MCP-compatible client → get access to GitHub repositories and issues without leaving your AI workflow.

## What it does

- Search GitHub repositories
- Get repository details
- List repository issues

## Quick start

```bash
export GITHUB_TOKEN=your_token

# stdio (for Claude Desktop / MCP clients)
./gradlew run

# HTTP
MCP_TRANSPORT_MODE=HTTP ./gradlew run
```

## Docker

```bash
docker-compose up
```

## Transport modes

| Mode | Use case |
|------|----------|
| `STDIO` | Claude Desktop, MCP CLI clients (default) |
| `HTTP` | REST clients, web integrations |
| `HYBRID` | Both simultaneously |

## Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `GITHUB_TOKEN` | — | GitHub personal access token |
| `MCP_TRANSPORT_MODE` | `STDIO` | `STDIO` / `HTTP` / `HYBRID` |
| `MCP_HTTP_PORT` | `8080` | HTTP server port |
