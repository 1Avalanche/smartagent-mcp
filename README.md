# GitHub MCP Server

MCP server that exposes GitHub API and a reminder system as tools for AI assistants (Claude, Cursor, etc.).

Connect any MCP-compatible client → query GitHub and schedule reminders without leaving your AI workflow. Due reminders are delivered to Telegram.

## What it does

**GitHub tools**
- Search GitHub repositories
- Get repository details
- List repository issues

**Reminder tools**
- Create a reminder with a scheduled delivery time
- List all pending reminders
- Get pending reminder count

**Background scheduler**
- Polls for due reminders every 60 seconds
- Delivers via Telegram bot (falls back to log if token not set)
- Failed deliveries are skipped and retried on the next tick

## Quick start

```bash
export GITHUB_TOKEN=your_token
export TELEGRAM_BOT_TOKEN=your_bot_token   # optional — logs if missing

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
| `TELEGRAM_BOT_TOKEN` | — | Telegram bot token; falls back to logging if absent |
| `DB_PATH` | `reminders.db` | SQLite database file path |
| `MCP_TRANSPORT_MODE` | `STDIO` | `STDIO` / `HTTP` / `HYBRID` |
| `MCP_HTTP_PORT` | `8080` | HTTP server port |
